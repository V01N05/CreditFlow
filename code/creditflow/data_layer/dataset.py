"""Database layer: DataSet (file loading) and DataTable (tabular records).

Implements SR-FR-0 Phase 1 (Steps 1-6): loading, filtering, validation,
stratified 80/20 split and approved-case median imputation.
"""

from __future__ import annotations

import csv
import math
import os
from typing import Dict, Iterable, List, Optional, Sequence, Tuple

import numpy as np

from .. import config


class ImputationError(Exception):
    """Raised when a feature has no valid values among approved training records
    (SR-FR-0, Step 6.6 -- IMPUTATION_ERROR)."""


class DataValidationError(Exception):
    """Raised when the dataset does not satisfy the SR-FR-0 preconditions."""


def _parse_value(raw: Optional[str]):
    """Convert a raw CSV cell into float / str / None (missing)."""
    if raw is None:
        return None
    text = raw.strip()
    if text == "" or text.lower() in {"na", "nan", "null", "none"}:
        return None
    try:
        return float(text)
    except ValueError:
        return text


def is_missing(value) -> bool:
    return value is None or (isinstance(value, float) and math.isnan(value))


def encode_category(feature: str, value) -> Optional[float]:
    """Ordinal-encode a categorical value using the fixed category list.
    Already-encoded numbers pass through; unknown labels become missing."""
    if is_missing(value):
        return None
    categories = config.CATEGORICAL_FEATURES[feature]
    if isinstance(value, (int, float)):
        return float(value) if 0 <= value < len(categories) else None
    text = str(value).strip().lower()
    for code, label in enumerate(categories):
        if label.lower() == text:
            return float(code)
    return None


class DataTable:
    """An in-memory table of records (one dict per row)."""

    def __init__(self, rows: Iterable[Dict], columns: Optional[Sequence[str]] = None):
        self._rows: List[Dict] = [dict(r) for r in rows]
        if columns is None:
            columns = list(self._rows[0].keys()) if self._rows else []
        self._columns: List[str] = list(columns)

    # ------------------------------------------------------------------ access
    def getRows(self) -> List[Dict]:
        return self._rows

    def getRow(self, index: int) -> Dict:
        return self._rows[index]

    def getColumns(self) -> List[str]:
        return self._columns

    def size(self) -> int:
        return len(self._rows)

    def __len__(self) -> int:
        return len(self._rows)

    def column(self, name: str) -> List:
        return [row.get(name) for row in self._rows]

    # -------------------------------------------------------------- transforms
    def filterRows(self, predicate) -> "DataTable":
        return DataTable([r for r in self._rows if predicate(r)], self._columns)

    def filterProductType(self, product: str = config.PRODUCT_VALUE) -> "DataTable":
        """SR-FR-0 Step 2: keep only records where product_type == "Credit Card".
        Tables without a product_type column are assumed to be pre-filtered."""
        if config.PRODUCT_COLUMN not in self._columns:
            return self
        return self.filterRows(lambda r: r.get(config.PRODUCT_COLUMN) == product)

    def selectColumns(self, columns: Sequence[str]) -> "DataTable":
        """SR-FR-0 Step 3: drop every column that is not listed."""
        missing = [c for c in columns if c not in self._columns]
        if missing:
            raise DataValidationError(f"Dataset is missing required columns: {missing}")
        return DataTable(({c: r.get(c) for c in columns} for r in self._rows), columns)

    def validate(self, features: Sequence[str] = config.FEATURES,
                 target: str = config.TARGET) -> "DataTable":
        """SR-FR-0 Step 4: drop rows with an invalid/missing target and make sure
        every feature value is numeric or an identifiable missing value."""
        kept = []
        for row in self._rows:
            label = row.get(target)
            if is_missing(label) or label not in (0, 1, 0.0, 1.0):
                continue
            clean = dict(row)
            clean[target] = int(label)
            for f in features:
                v = clean.get(f)
                if f in config.CATEGORICAL_FEATURES:
                    clean[f] = encode_category(f, v)
                elif not is_missing(v) and not isinstance(v, (int, float)):
                    clean[f] = None  # non-numeric -> marked missing for imputation
            kept.append(clean)
        return DataTable(kept, self._columns)

    def stratifiedSplit(self, test_ratio: float = config.TEST_RATIO,
                        seed: int = config.RANDOM_SEED,
                        target: str = config.TARGET) -> Tuple["DataTable", "DataTable"]:
        """SR-FR-0 Step 5: stratified random split preserving class proportions."""
        rng = np.random.default_rng(seed)
        labels = np.array([int(r[target]) for r in self._rows])
        test_idx: List[int] = []
        for cls in (0, 1):
            idx = np.nonzero(labels == cls)[0]
            idx = rng.permutation(idx)
            n_test = int(round(len(idx) * test_ratio))
            test_idx.extend(idx[:n_test].tolist())
        test_set = set(test_idx)
        train_rows = [r for i, r in enumerate(self._rows) if i not in test_set]
        test_rows = [self._rows[i] for i in sorted(test_set)]
        return DataTable(train_rows, self._columns), DataTable(test_rows, self._columns)

    def toArrays(self, features: Sequence[str] = config.FEATURES,
                 target: Optional[str] = config.TARGET) -> Tuple[np.ndarray, Optional[np.ndarray]]:
        """Return (X, y) numpy arrays; missing values become NaN."""
        X = np.array(
            [[np.nan if is_missing(r.get(f)) else float(r.get(f)) for f in features]
             for r in self._rows],
            dtype=float,
        ).reshape(len(self._rows), len(features))
        y = None
        if target is not None:
            y = np.array([int(r[target]) for r in self._rows], dtype=np.int64)
        return X, y

    # -------------------------------------------------------------- imputation
    @staticmethod
    def imputeMissingValues(training_table: "DataTable", testing_table: "DataTable",
                            features: Optional[Sequence[str]] = None,
                            target: str = config.TARGET):
        """SR-FR-0 Step 6: replace missing feature values with the median of that
        feature computed from *approved* training records only (categorical
        attributes use the most frequent approved category instead).

        Returns (imputed_training_table, imputed_testing_table, medians).
        Raises ImputationError if a feature has no valid approved values.
        """
        if features is None:
            features = [f for f in config.FEATURES if f in training_table.getColumns()]

        approved = [r for r in training_table.getRows() if r.get(target) in (1, 1.0)]
        medians: Dict[str, float] = {}
        for attribute in features:
            values = [float(r[attribute]) for r in approved if not is_missing(r.get(attribute))]
            if len(values) == 0:
                raise ImputationError(
                    f"IMPUTATION_ERROR: feature '{attribute}' has no valid values "
                    "among approved training records."
                )
            if attribute in config.CATEGORICAL_FEATURES:
                uniques, counts = np.unique(values, return_counts=True)
                medians[attribute] = float(uniques[int(np.argmax(counts))])
            else:
                medians[attribute] = float(np.median(values))

        def fill(table: "DataTable") -> "DataTable":
            out = []
            for r in table.getRows():
                row = dict(r)
                for attribute in features:
                    if is_missing(row.get(attribute)):
                        row[attribute] = medians[attribute]
                out.append(row)
            return DataTable(out, table.getColumns())

        return fill(training_table), fill(testing_table), medians


class DataSet:
    """Loads the historical credit approval dataset from persistent storage."""

    def __init__(self, path: Optional[str] = None):
        self.path = str(path) if path is not None else str(config.DATA_PATH)

    def readFile(self, csv_file_path: Optional[str] = None) -> DataTable:
        """Load a CSV file into a DataTable.

        Raises FileNotFoundError (a controlled exception) when the path does not
        exist, as required by SR-FR-3 Exception Case 2.
        """
        path = str(csv_file_path) if csv_file_path is not None else self.path
        if not os.path.isfile(path):
            raise FileNotFoundError(f"Dataset file not found: {path}")
        with open(path, newline="", encoding="utf-8") as handle:
            reader = csv.DictReader(handle)
            columns = list(reader.fieldnames or [])
            rows = []
            for raw in reader:
                row = {}
                for k, v in raw.items():
                    if k == config.ID_COLUMN or k == config.PRODUCT_COLUMN:
                        row[k] = v.strip() if v is not None else None
                    else:
                        row[k] = _parse_value(v)
                rows.append(row)
        return DataTable(rows, columns)

    def loadTrainingTable(self, csv_file_path: Optional[str] = None) -> DataTable:
        """Steps 1-4: read, filter to credit cards, keep model columns, validate."""
        table = self.readFile(csv_file_path)
        table = table.filterProductType()
        table = table.selectColumns(list(config.FEATURES) + [config.TARGET])
        table = table.validate()
        if table.size() < 10:
            raise DataValidationError("Not enough valid credit card records to train.")
        return table
