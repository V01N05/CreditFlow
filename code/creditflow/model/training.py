"""End-to-end SR-FR-0 training pipeline (offline / maintenance step)."""

from __future__ import annotations

import time
from typing import Callable, Optional

from .. import config
from ..data_layer.dataset import DataSet, DataTable
from .random_forest import RandomForest


def train_model(csv_path=config.DATA_PATH, model_path=config.MODEL_PATH,
                n_trees: int = config.N_TREES, save: bool = True,
                progress: Optional[Callable[[int, int], None]] = None,
                log: Callable[[str], None] = print) -> RandomForest:
    started = time.time()

    # Phase 1 -- load, filter, validate.
    table = DataSet(csv_path).loadTrainingTable()
    log(f"Loaded {table.size():,} valid credit card records")

    # Step 5 -- stratified 80/20 split (seed 42).
    train_table, test_table = table.stratifiedSplit()
    log(f"Split: {train_table.size():,} training / {test_table.size():,} testing")

    # Step 6 -- approved-case median imputation (raises ImputationError).
    train_table, test_table, medians = DataTable.imputeMissingValues(train_table, test_table)

    X_train, y_train = train_table.toArrays()
    X_test, y_test = test_table.toArrays()

    # Phases 2-5 -- build the forest.
    forest = RandomForest(n_trees=n_trees)
    forest.medians = medians
    forest.train(X_train, y_train, progress=progress)

    # Phase 6 -- validation on the untouched testing subset.
    metrics = forest.validateModel(X_test, y_test)
    forest.metadata = {
        "trained_at": time.strftime("%Y-%m-%d %H:%M:%S"),
        "training_seconds": round(time.time() - started, 1),
        "n_train": train_table.size(),
        "n_test": test_table.size(),
        "n_total": table.size(),
        "approved_rate": float(y_train.mean()),
        "total_nodes": sum(t.count() for t in forest.trees),
    }
    log(
        "Validation -> accuracy {accuracy:.4f} | precision {precision:.4f} | "
        "recall {recall:.4f} | F1 {f1:.4f}".format(**metrics)
    )
    log("Confusion matrix -> {}".format(metrics["confusion_matrix"]))

    # Phase 7 -- persist.
    if save:
        path = forest.save(model_path)
        log(f"Model saved to {path}")
    return forest
