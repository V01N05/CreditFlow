"""Shared pytest fixtures for the CreditFlow test suite."""

import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "code"))

from creditflow import config  # noqa: E402
from creditflow.data_layer.reference import ReferenceData  # noqa: E402
from creditflow.model.training import train_model  # noqa: E402

# Complete application forms built from real dataset rows.
CUST100000 = {
    "age": 40, "occupation_status": "Employed", "years_employed": 17.2,
    "annual_income": 25579, "credit_score": 692, "credit_history_years": 5.3,
    "savings_assets": 895, "current_debt": 10820, "defaults_on_file": 0,
    "delinquencies_last_2yrs": 0, "derogatory_marks": 0, "loan_intent": "Business",
    "loan_amount": 600, "interest_rate": 17.02,
}
CUST100005 = {
    "age": 32, "occupation_status": "Employed", "years_employed": 13.4,
    "annual_income": 32015, "credit_score": 570, "credit_history_years": 7.3,
    "savings_assets": 253, "current_debt": 1120, "defaults_on_file": 0,
    "delinquencies_last_2yrs": 0, "derogatory_marks": 2, "loan_intent": "Personal",
    "loan_amount": 37000, "interest_rate": 22.92,
}


@pytest.fixture(scope="session")
def trained(tmp_path_factory):
    """Run the full SR-FR-0 pipeline once (100 trees, seed 42) into a temp file."""
    model_path = tmp_path_factory.mktemp("model") / "model.json.gz"
    logs = []
    forest = train_model(config.DATA_PATH, model_path, log=logs.append)
    return {"forest": forest, "path": model_path, "logs": logs}


@pytest.fixture(scope="session")
def reference():
    return ReferenceData.fromCsv(config.DATA_PATH)


@pytest.fixture
def cust100000():
    return dict(CUST100000)


@pytest.fixture
def cust100005():
    return dict(CUST100005)
