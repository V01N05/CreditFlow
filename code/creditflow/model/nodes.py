"""Decision tree nodes: DecisionNode (abstract), InternalNode and LeafNode."""

from __future__ import annotations

from typing import Dict, List, Mapping

import numpy as np

from .. import config
from ..data_layer.dataset import DataTable

APPROVED = 1
DENIED = 0


class DecisionNode:
    """Abstract node of a decision tree."""

    def isLeaf(self) -> bool:  # pragma: no cover - abstract
        raise NotImplementedError

    def evaluate(self, form: Mapping) -> int:  # pragma: no cover - abstract
        raise NotImplementedError

    def toDict(self) -> Dict:  # pragma: no cover - abstract
        raise NotImplementedError

    @staticmethod
    def fromDict(data: Dict, features=config.FEATURES) -> "DecisionNode":
        if "c" in data:
            return LeafNode(int(data["c"]))
        return InternalNode(
            features[data["f"]],
            float(data["t"]),
            DecisionNode.fromDict(data["l"], features),
            DecisionNode.fromDict(data["r"], features),
            feature_index=int(data["f"]),
        )


class LeafNode(DecisionNode):
    """A terminal node holding a classification: Approved (1) or Denied (0)."""

    def __init__(self, classification: int):
        if classification not in (APPROVED, DENIED):
            raise ValueError("Leaf classification must be 0 or 1")
        self.classification = int(classification)

    @staticmethod
    def majorityClass(table, target: str = config.TARGET) -> int:
        """Majority classification of a table; an exact tie returns Denied (0)
        (SR-FR-0, Step 12). Accepts a DataTable or an array of labels."""
        if isinstance(table, DataTable):
            labels = np.array([int(v) for v in table.column(target)], dtype=np.int64)
        else:
            labels = np.asarray(table, dtype=np.int64)
        ones = int(labels.sum())
        zeros = int(labels.size - ones)
        return APPROVED if ones > zeros else DENIED

    def isLeaf(self) -> bool:
        return True

    def evaluate(self, form: Mapping) -> int:
        return self.classification

    def toDict(self) -> Dict:
        return {"c": self.classification}

    def count(self) -> int:
        return 1

    def depth(self) -> int:
        return 0


class InternalNode(DecisionNode):
    """A decision node: records with attribute <= threshold go left, others right."""

    def __init__(self, attribute: str, threshold: float,
                 left: DecisionNode = None, right: DecisionNode = None,
                 feature_index: int = None):
        self.attribute = attribute
        self.threshold = float(threshold)
        self.left = left
        self.right = right
        self.feature_index = (config.FEATURES.index(attribute)
                              if feature_index is None and attribute in config.FEATURES
                              else feature_index)

    @staticmethod
    def split(table: DataTable, attribute: str, threshold: float) -> List[DataTable]:
        """SR-FR-0 Step 13: table1 = attribute <= threshold, table2 = attribute > threshold."""
        table1 = table.filterRows(lambda r: float(r[attribute]) <= threshold)
        table2 = table.filterRows(lambda r: float(r[attribute]) > threshold)
        return [table1, table2]

    def isLeaf(self) -> bool:
        return False

    def evaluate(self, form: Mapping) -> int:
        """SR-FR-0 Step 25: walk the tree for a single applicant."""
        value = float(form[self.attribute])
        child = self.left if value <= self.threshold else self.right
        return child.evaluate(form)

    def toDict(self) -> Dict:
        return {"f": self.feature_index, "t": self.threshold,
                "l": self.left.toDict(), "r": self.right.toDict()}

    def count(self) -> int:
        return 1 + self.left.count() + self.right.count()

    def depth(self) -> int:
        return 1 + max(self.left.depth(), self.right.depth())
