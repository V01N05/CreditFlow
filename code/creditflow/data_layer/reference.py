"""Reference data of approved credit card applicants used for nearest-neighbour
comparisons (SR-FR-2 Step 6 and SR-FR-3 Step 2).

The raw records never leave the server: only the single selected neighbour's
comparison values are passed up to the business-logic layer.
"""

from __future__ import annotations

from typing import List, Optional

import numpy as np

from .. import config
from .dataset import DataSet, DataTable, is_missing

STATUS_OK = "ok"
STATUS_EMPTY = "empty"            # SR-FR-3 Exception Case 1
STATUS_UNAVAILABLE = "unavailable"  # SR-FR-3 Exception Case 2

SIMILARITY_ATTRIBUTES = list(config.SIMILARITY_SCALES.keys())


class ReferenceData:
    """Approved credit-card records held as numpy arrays for fast distance search."""

    def __init__(self, table: Optional[DataTable] = None, status: str = STATUS_OK):
        self.status = status
        self.ids: List[str] = []
        self.values = np.zeros((0, len(SIMILARITY_ATTRIBUTES)))
        if table is not None and status == STATUS_OK:
            self._build(table)

    @classmethod
    def fromCsv(cls, path=config.DATA_PATH) -> "ReferenceData":
        try:
            table = DataSet(path).readFile()
        except (FileNotFoundError, OSError, UnicodeDecodeError):
            return cls(status=STATUS_UNAVAILABLE)
        return cls.fromTable(table)

    @classmethod
    def fromTable(cls, table: DataTable) -> "ReferenceData":
        required = SIMILARITY_ATTRIBUTES + [config.TARGET, config.ID_COLUMN]
        if any(c not in table.getColumns() for c in required):
            return cls(status=STATUS_UNAVAILABLE)
        return cls(table)

    @classmethod
    def fromRecords(cls, records: List[dict]) -> "ReferenceData":
        columns = list(records[0].keys()) if records else SIMILARITY_ATTRIBUTES + [
            config.TARGET, config.ID_COLUMN]
        return cls.fromTable(DataTable(records, columns))

    def _build(self, table: DataTable) -> None:
        approved = table.filterProductType().filterRows(
            lambda r: r.get(config.TARGET) in (1, 1.0))
        ids, values = [], []
        for row in approved.getRows():
            vals = [row.get(a) for a in SIMILARITY_ATTRIBUTES]
            # Never compute a distance from invalid data (Exception Case 2).
            if any(is_missing(v) or not isinstance(v, (int, float)) for v in vals):
                continue
            ids.append(str(row.get(config.ID_COLUMN)))
            values.append([float(v) for v in vals])
        self.ids = ids
        self.values = np.array(values, dtype=float).reshape(len(values), len(SIMILARITY_ATTRIBUTES))
        if not ids:
            self.status = STATUS_EMPTY

    def size(self) -> int:
        return len(self.ids)

    def record(self, index: int) -> dict:
        rec = {a: float(self.values[index, j]) for j, a in enumerate(SIMILARITY_ATTRIBUTES)}
        rec[config.ID_COLUMN] = self.ids[index]
        return rec

    def distances(self, form: dict) -> np.ndarray:
        """Vectorised SR-FR-3 similarity distance from every approved record."""
        applicant = np.array([float(form[a]) for a in SIMILARITY_ATTRIBUTES])
        scales = np.array([config.SIMILARITY_SCALES[a] for a in SIMILARITY_ATTRIBUTES])
        diff = np.minimum(1.0, np.abs(self.values - applicant) / scales)
        return diff.sum(axis=1) / len(SIMILARITY_ATTRIBUTES)

    def nearest(self, form: dict, mask: Optional[np.ndarray] = None) -> Optional[dict]:
        """Closest approved record (ties -> lexicographically smallest customer_id)."""
        if self.size() == 0:
            return None
        dist = self.distances(form)
        if mask is not None:
            dist = np.where(mask, dist, np.inf)
        best = float(dist.min())
        if not np.isfinite(best):
            return None
        tied = np.nonzero(np.abs(dist - best) <= 1e-12)[0]
        index = min(tied, key=lambda i: self.ids[i])
        rec = self.record(int(index))
        rec["distance"] = best
        return rec
