"""Run the CreditFlow web application.

Usage:
    python code/app.py            # http://127.0.0.1:5000
    python code/app.py --port 8000
"""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from creditflow.ui.web import CreditFlowService, create_app  # noqa: E402


def main() -> None:
    parser = argparse.ArgumentParser(description="Run the CreditFlow web app.")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=5000)
    args = parser.parse_args()

    print("Loading CreditFlow model ...")
    app = create_app(CreditFlowService())
    print(f"CreditFlow is running at http://{args.host}:{args.port}")
    app.run(host=args.host, port=args.port, debug=False)


if __name__ == "__main__":
    main()
