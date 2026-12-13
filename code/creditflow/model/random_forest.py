"""RandomForest: bootstrap training, majority voting, validation and persistence
(SR-FR-0 Phases 2, 5, 6 and 7)."""

from __future__ import annotations

import gzip
import json
import os
import tempfile
import time
from typing import Callable, Dict, List, Mapping, Optional, Sequence

import numpy as np

from .. import config
from .decision_tree import DecisionTree
from .nodes import APPROVED, DENIED, DecisionNode


class RandomForest:
    def __init__(self, n_trees: int = config.N_TREES, seed: int = config.RANDOM_SEED,
                 features: Sequence[str] = config.FEATURES,
                 max_depth: int = config.MAX_DEPTH):
        self.n_trees = n_trees
        self.seed = seed
        self.features = list(features)
        self.max_depth = max_depth
        self.trees: List[DecisionNode] = []
        self.medians: Dict[str, float] = {}
        self.validation: Dict = {}
        self.metadata: Dict = {}

    # ------------------------------------------------------------------ training
    def train(self, X: np.ndarray, y: np.ndarray,
              progress: Optional[Callable[[int, int], None]] = None) -> "RandomForest":
        """createRandomForest(): N bootstrap selections with replacement per tree.
        A single seeded generator advances through bootstrap sampling and feature
        selection so results are reproducible."""
        X = np.asarray(X, dtype=float)
        y = np.asarray(y, dtype=np.int64)
        rng = np.random.default_rng(self.seed)
        n = X.shape[0]
        self.trees = []
        for i in range(self.n_trees):
            sample = rng.integers(0, n, size=n)  # random_integer(0, N-1), N times
            tree = DecisionTree(rng=rng, features=self.features, max_depth=self.max_depth)
            tree.fit(X[sample], y[sample])
            self.trees.append(tree.root)
            if progress:
                progress(i + 1, self.n_trees)
        return self

    # ---------------------------------------------------------------- prediction
    @staticmethod
    def countClassifications(votes: Sequence[int]) -> int:
        """Majority vote: Approved only if approved_votes > half the trees.
        An exact tie is Denied (0) (SR-FR-0, Step 26)."""
        votes = list(votes)
        approved_votes = sum(int(v) for v in votes)
        return APPROVED if approved_votes > len(votes) / 2 else DENIED

    def _vector(self, form: Mapping) -> np.ndarray:
        return np.array([[float(form[f]) for f in self.features]], dtype=float)

    def getVotes(self, form: Mapping) -> List[int]:
        return [tree.evaluate(form) for tree in self.trees]

    def getPrediction(self, form: Mapping) -> int:
        return self.countClassifications(self.getVotes(form))

    def predictBatchVotes(self, X: np.ndarray) -> np.ndarray:
        """Number of Approved votes per record."""
        X = np.asarray(X, dtype=float)
        total = np.zeros(X.shape[0], dtype=np.int64)
        for root in self.trees:
            total += _predict_tree_batch(root, X)
        return total

    def predictBatch(self, X: np.ndarray) -> np.ndarray:
        votes = self.predictBatchVotes(X)
        return (votes > len(self.trees) / 2).astype(np.int64)

    # ---------------------------------------------------------------- validation
    def validateModel(self, X: np.ndarray, y: np.ndarray) -> Dict:
        """Accuracy, precision, recall, F1 and confusion matrix with Approved (1)
        as the positive class (SR-FR-0, Step 28)."""
        y = np.asarray(y, dtype=np.int64)
        pred = self.predictBatch(X)
        self.validation = compute_metrics(y, pred)
        return self.validation

    # ----------------------------------------------------------------- persistence
    def toDict(self) -> Dict:
        return {
            "format": "creditflow-random-forest/1",
            "config": {
                "n_trees": self.n_trees,
                "seed": self.seed,
                "max_depth": self.max_depth,
                "features_per_node": config.FEATURES_PER_NODE,
                "min_records_to_split": config.MIN_RECORDS_TO_SPLIT,
                "min_records_per_child": config.MIN_RECORDS_PER_CHILD,
                "test_ratio": config.TEST_RATIO,
            },
            "features": self.features,
            "medians": self.medians,
            "validation": self.validation,
            "metadata": self.metadata,
            "trees": [t.toDict() for t in self.trees],
        }

    def save(self, path=config.MODEL_PATH) -> str:
        """Write atomically so a failed run never overwrites an existing model."""
        path = str(path)
        os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
        fd, tmp = tempfile.mkstemp(dir=os.path.dirname(path) or ".", suffix=".tmp")
        os.close(fd)
        try:
            with gzip.open(tmp, "wt", encoding="utf-8") as fh:
                json.dump(self.toDict(), fh, separators=(",", ":"))
            os.replace(tmp, path)
        finally:
            if os.path.exists(tmp):
                os.remove(tmp)
        return path

    @classmethod
    def load(cls, path=config.MODEL_PATH) -> "RandomForest":
        with gzip.open(str(path), "rt", encoding="utf-8") as fh:
            data = json.load(fh)
        cfg = data["config"]
        forest = cls(n_trees=cfg["n_trees"], seed=cfg["seed"],
                     features=data["features"], max_depth=cfg["max_depth"])
        forest.trees = [DecisionNode.fromDict(t, forest.features) for t in data["trees"]]
        forest.medians = data.get("medians", {})
        forest.validation = data.get("validation", {})
        forest.metadata = data.get("metadata", {})
        return forest


def _predict_tree_batch(root: DecisionNode, X: np.ndarray) -> np.ndarray:
    out = np.zeros(X.shape[0], dtype=np.int64)
    stack = [(root, np.arange(X.shape[0]))]
    while stack:
        node, idx = stack.pop()
        if idx.size == 0:
            continue
        if node.isLeaf():
            out[idx] = node.classification
            continue
        go_left = X[idx, node.feature_index] <= node.threshold
        stack.append((node.left, idx[go_left]))
        stack.append((node.right, idx[~go_left]))
    return out


def compute_metrics(y_true: np.ndarray, y_pred: np.ndarray) -> Dict:
    y_true = np.asarray(y_true, dtype=np.int64)
    y_pred = np.asarray(y_pred, dtype=np.int64)
    tp = int(((y_true == 1) & (y_pred == 1)).sum())
    tn = int(((y_true == 0) & (y_pred == 0)).sum())
    fp = int(((y_true == 0) & (y_pred == 1)).sum())
    fn = int(((y_true == 1) & (y_pred == 0)).sum())
    total = tp + tn + fp + fn
    accuracy = (tp + tn) / total if total else 0.0
    precision = tp / (tp + fp) if (tp + fp) else 0.0
    recall = tp / (tp + fn) if (tp + fn) else 0.0
    f1 = 2 * precision * recall / (precision + recall) if (precision + recall) else 0.0
    return {
        "accuracy": accuracy,
        "precision": precision,
        "recall": recall,
        "f1": f1,
        "confusion_matrix": {"tp": tp, "tn": tn, "fp": fp, "fn": fn},
        "n_test": total,
        "correct": tp + tn,
    }
