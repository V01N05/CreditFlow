"""Train the CreditFlow Random Forest (SR-FR-0) and save it to models/.

Usage:
    python code/train.py                # 100 trees, seed 42
    python code/train.py --trees 25     # quicker experiment
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from creditflow import config  # noqa: E402
from creditflow.data_layer.dataset import ImputationError  # noqa: E402
from creditflow.model.training import train_model  # noqa: E402


def main() -> int:
    parser = argparse.ArgumentParser(description="Train the CreditFlow Random Forest.")
    parser.add_argument("--data", default=str(config.DATA_PATH), help="CSV dataset path")
    parser.add_argument("--out", default=str(config.MODEL_PATH), help="Where to save the model")
    parser.add_argument("--trees", type=int, default=config.N_TREES, help="Number of trees")
    args = parser.parse_args()

    def progress(done, total):
        bar = "#" * int(30 * done / total)
        print(f"\r  building trees [{bar:<30}] {done}/{total}", end="", flush=True)
        if done == total:
            print()

    try:
        forest = train_model(args.data, args.out, n_trees=args.trees, progress=progress)
    except ImputationError as exc:
        print(f"Training aborted: {exc}\nThe existing saved model was not modified.")
        return 1
    except FileNotFoundError as exc:
        print(f"Training aborted: {exc}")
        return 1

    acc = forest.validation["accuracy"]
    verdict = "PASS" if acc >= 0.90 else "BELOW TARGET"
    print(f"NFR-01 accuracy target (>= 90%): {acc * 100:.2f}% -> {verdict}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
