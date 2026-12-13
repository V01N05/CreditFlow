"""Central configuration for CreditFlow (SR-FR-0 "Random Forest Configuration" table)."""

import math
from pathlib import Path

# ---------------------------------------------------------------------------
# Paths
# ---------------------------------------------------------------------------
PROJECT_ROOT = Path(__file__).resolve().parents[2]
DATA_PATH = PROJECT_ROOT / "data" / "Credit_Card_Only_2025.csv"
MODEL_PATH = PROJECT_ROOT / "models" / "creditflow_model.json.gz"

# ---------------------------------------------------------------------------
# Dataset schema
# ---------------------------------------------------------------------------
TARGET = "loan_status"
ID_COLUMN = "customer_id"
PRODUCT_COLUMN = "product_type"
PRODUCT_VALUE = "Credit Card"

# The ten core financial attributes from SR-FR-0 "Inputs and Sources".
CORE_FEATURES = [
    "annual_income",
    "credit_score",
    "current_debt",
    "debt_to_income_ratio",
    "payment_to_income_ratio",
    "savings_assets",
    "credit_history_years",
    "defaults_on_file",
    "delinquencies_last_2yrs",
    "derogatory_marks",
]

# All 17 predictive attributes (Testing document, Section 1.2). The ten core
# attributes come first so they keep their place in the predefined feature
# order used for tie-breaking in decision_maker() (SR-FR-0, Step 20).
FEATURES = CORE_FEATURES + [
    "age",
    "years_employed",
    "loan_amount",
    "interest_rate",
    "loan_to_income_ratio",
    "occupation_status",
    "loan_intent",
]

# Categorical attributes are ordinal-encoded using these fixed category lists
# (SR-FR-1 Step 5: "the same representation used when training").
CATEGORICAL_FEATURES = {
    "occupation_status": ["Employed", "Self-Employed", "Student"],
    "loan_intent": ["Business", "Debt Consolidation", "Education",
                    "Home Improvement", "Medical", "Personal"],
}

# In the dataset, the yearly payment on the requested credit is exactly one
# third of the requested amount: payment_to_income = (loan_amount / 3) / income.
PAYMENT_YEARS = 3.0

# ---------------------------------------------------------------------------
# Random Forest hyper-parameters
# ---------------------------------------------------------------------------
N_TREES = 100
MAX_DEPTH = 20
MIN_RECORDS_TO_SPLIT = 4
MIN_RECORDS_PER_CHILD = 2
FEATURES_PER_NODE = int(math.floor(math.sqrt(len(FEATURES))))  # floor(sqrt(17)) = 4
TEST_RATIO = 0.20
RANDOM_SEED = 42

# ---------------------------------------------------------------------------
# SR-FR-3 similarity normalisation scales (Step 2)
# ---------------------------------------------------------------------------
SIMILARITY_SCALES = {
    "credit_score": 100.0,
    "annual_income": 50_000.0,
    "current_debt": 20_000.0,
    "debt_to_income_ratio": 0.20,
    "payment_to_income_ratio": 0.20,
    "savings_assets": 5_000.0,
    "credit_history_years": 10.0,
    "defaults_on_file": 1.0,
    "delinquencies_last_2yrs": 3.0,
    "derogatory_marks": 2.0,
}

# Attributes shown side by side in the denial comparison (SR-FR-3, Step 3).
COMPARISON_ATTRIBUTES = [
    "credit_score",
    "annual_income",
    "current_debt",
    "debt_to_income_ratio",
    "payment_to_income_ratio",
]

FEATURE_LABELS = {
    "annual_income": "Annual income",
    "credit_score": "Credit score",
    "current_debt": "Current debt",
    "debt_to_income_ratio": "Debt-to-income ratio",
    "payment_to_income_ratio": "Payment-to-income ratio",
    "savings_assets": "Savings & assets",
    "credit_history_years": "Credit history (years)",
    "defaults_on_file": "Defaults on file",
    "delinquencies_last_2yrs": "Delinquencies (last 2 yrs)",
    "derogatory_marks": "Derogatory marks",
    "age": "Age",
    "years_employed": "Years employed",
    "loan_amount": "Requested credit",
    "interest_rate": "Interest rate",
    "loan_to_income_ratio": "Credit-to-income ratio",
    "occupation_status": "Occupation status",
    "loan_intent": "Primary use",
}

# How each attribute is formatted for display.
FEATURE_KINDS = {
    "annual_income": "money",
    "credit_score": "score",
    "current_debt": "money",
    "debt_to_income_ratio": "ratio",
    "payment_to_income_ratio": "ratio",
    "savings_assets": "money",
    "credit_history_years": "years",
    "defaults_on_file": "count",
    "delinquencies_last_2yrs": "count",
    "derogatory_marks": "count",
}
