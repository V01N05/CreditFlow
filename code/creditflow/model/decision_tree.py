"""DecisionTree: createTree() and decision_maker() from SR-FR-0 Phases 3-4."""

from __future__ import annotations

from typing import Optional, Sequence, Tuple

import numpy as np

from .. import config
from ..data_layer.dataset import DataTable
from .nodes import DecisionNode, InternalNode, LeafNode

_EPS = 1e-12


def gini_from_counts(ones: float, total: float) -> float:
    """Gini = 1 - (p0^2 + p1^2)."""
    if total == 0:
        return 0.0
    p1 = ones / total
    p0 = 1.0 - p1
    return 1.0 - (p0 * p0 + p1 * p1)


class DecisionTree:
    """A single CART-style tree trained with Gini impurity and random feature
    subsets at every node."""

    def __init__(self, rng: Optional[np.random.Generator] = None,
                 features: Sequence[str] = config.FEATURES,
                 max_depth: int = config.MAX_DEPTH,
                 min_records_to_split: int = config.MIN_RECORDS_TO_SPLIT,
                 min_records_per_child: int = config.MIN_RECORDS_PER_CHILD,
                 features_per_node: int = config.FEATURES_PER_NODE):
        self.rng = rng if rng is not None else np.random.default_rng(config.RANDOM_SEED)
        self.features = list(features)
        self.max_depth = max_depth
        self.min_records_to_split = min_records_to_split
        self.min_records_per_child = min_records_per_child
        self.features_per_node = min(features_per_node, len(self.features))
        self.root: Optional[DecisionNode] = None

    # ----------------------------------------------------------------- helpers
    def _as_arrays(self, table, target: str = config.TARGET) -> Tuple[np.ndarray, np.ndarray]:
        if isinstance(table, DataTable):
            cols = [f for f in self.features if f in table.getColumns()]
            if cols != self.features:
                # Tables used in unit tests may hold only some features: fill the rest with 0.
                X = np.zeros((table.size(), len(self.features)))
                for j, f in enumerate(self.features):
                    if f in table.getColumns():
                        X[:, j] = [float(v) for v in table.column(f)]
                y = np.array([int(v) for v in table.column(target)], dtype=np.int64)
                return X, y
            return table.toArrays(self.features, target)
        X, y = table
        return np.asarray(X, dtype=float), np.asarray(y, dtype=np.int64)

    # -------------------------------------------------------------- Gini impurity
    def calculateGiniImpurity(self, table, target: str = config.TARGET) -> float:
        """Gini impurity of a node. Accepts a DataTable or an array of labels."""
        if isinstance(table, DataTable):
            labels = np.array([int(v) for v in table.column(target)], dtype=np.int64)
        else:
            labels = np.asarray(table, dtype=np.int64)
        return gini_from_counts(float(labels.sum()), float(labels.size))

    # ------------------------------------------------------------ decision_maker
    def decisionMaker(self, table, target_attribute: str = config.TARGET):
        """Return (best_attribute, best_threshold) or (None, None) when a stopping
        condition is met. Accepts a DataTable or an (X, y) tuple."""
        X, y = self._as_arrays(table, target_attribute)
        index, threshold = self._decision_maker(X, y)
        if index is None:
            return None, None
        return self.features[index], threshold

    def _decision_maker(self, X: np.ndarray, y: np.ndarray):
        n = y.size
        if n == 0:
            return None, None
        ones = float(y.sum())
        # Stopping condition: all records share the same classification.
        if ones == 0 or ones == n:
            return None, None
        # Stopping condition: fewer than four records.
        if n < self.min_records_to_split:
            return None, None

        best_gini = gini_from_counts(ones, n)
        best_index: Optional[int] = None
        best_threshold: Optional[float] = None

        # Step 18: a fresh random subset of m features at every node.
        candidates = self.rng.choice(len(self.features), self.features_per_node, replace=False)
        m = self.min_records_per_child

        for index in candidates:
            index = int(index)
            column = X[:, index]
            order = np.argsort(column, kind="mergesort")
            xs = column[order]
            ys = y[order]
            # Candidate boundaries between consecutive *unique* values.
            boundary = np.nonzero(xs[:-1] != xs[1:])[0]
            if boundary.size == 0:
                continue
            n_left = boundary + 1
            n_right = n - n_left
            valid = (n_left >= m) & (n_right >= m)
            if not valid.any():
                continue
            boundary = boundary[valid]
            n_left = n_left[valid].astype(float)
            n_right = n_right[valid].astype(float)
            cum_ones = np.cumsum(ys, dtype=float)
            left_ones = cum_ones[boundary]
            right_ones = ones - left_ones
            p_l = left_ones / n_left
            p_r = right_ones / n_right
            gini_l = 1.0 - (p_l ** 2 + (1.0 - p_l) ** 2)
            gini_r = 1.0 - (p_r ** 2 + (1.0 - p_r) ** 2)
            weighted = (n_left / n) * gini_l + (n_right / n) * gini_r

            k = int(np.argmin(weighted))  # first minimum => lowest threshold
            g = float(weighted[k])
            threshold = (xs[boundary[k]] + xs[boundary[k] + 1]) / 2.0

            if g < best_gini - _EPS:
                best_gini, best_index, best_threshold = g, index, float(threshold)
            elif abs(g - best_gini) <= _EPS and best_index is not None:
                # Tie: earliest attribute in the predefined feature order wins.
                if index < best_index:
                    best_index, best_threshold = index, float(threshold)
                elif index == best_index and threshold < best_threshold:
                    best_threshold = float(threshold)

        return best_index, best_threshold

    # ---------------------------------------------------------------- createTree
    def createTree(self, table, target_attribute: str = config.TARGET, depth: int = 0) -> DecisionNode:
        """Recursively build a tree from a DataTable or an (X, y) tuple."""
        X, y = self._as_arrays(table, target_attribute)
        return self._create_tree(X, y, depth)

    def _create_tree(self, X: np.ndarray, y: np.ndarray, depth: int) -> DecisionNode:
        if depth >= self.max_depth:
            return LeafNode(LeafNode.majorityClass(y))
        index, threshold = self._decision_maker(X, y)
        if index is None:
            return LeafNode(LeafNode.majorityClass(y))
        mask = X[:, index] <= threshold
        node = InternalNode(self.features[index], threshold, feature_index=index)
        node.left = self._create_tree(X[mask], y[mask], depth + 1)
        node.right = self._create_tree(X[~mask], y[~mask], depth + 1)
        return node

    def fit(self, X: np.ndarray, y: np.ndarray) -> "DecisionTree":
        self.root = self._create_tree(np.asarray(X, dtype=float), np.asarray(y, dtype=np.int64), 0)
        return self

    # --------------------------------------------------------------- prediction
    def predict(self, form) -> int:
        return self.root.evaluate(form)

    def predictBatch(self, X: np.ndarray) -> np.ndarray:
        """Vectorised traversal of many records at once."""
        X = np.asarray(X, dtype=float)
        out = np.zeros(X.shape[0], dtype=np.int64)
        stack = [(self.root, np.arange(X.shape[0]))]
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
