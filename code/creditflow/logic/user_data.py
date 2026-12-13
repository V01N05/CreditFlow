"""UserData: applicant form validation and derived-ratio computation (SR-FR-1 Steps 1-6)."""

from __future__ import annotations

import math
from typing import Dict, Mapping, Optional

from .. import config
from ..data_layer.dataset import encode_category

# field -> (label, min, max, integer_only)
NUMERIC_FIELDS = {
    "age": ("Age", 18, 100, True),
    "years_employed": ("Years employed", 0, 60, False),
    "annual_income": ("Annual income", 1, 10_000_000, False),
    "credit_score": ("Credit score", 300, 850, True),
    "credit_history_years": ("Credit history", 0, 80, False),
    "savings_assets": ("Savings & assets", 0, 100_000_000, False),
    "current_debt": ("Current debt", 0, 100_000_000, False),
    "defaults_on_file": ("Defaults on file", 0, 1, True),
    "delinquencies_last_2yrs": ("Delinquencies", 0, 50, True),
    "derogatory_marks": ("Derogatory marks", 0, 50, True),
    "loan_amount": ("Requested credit", 100, 1_000_000, False),
}
OPTIONAL_NUMERIC_FIELDS = {
    "interest_rate": ("Interest rate", 0, 100, False),
    "required_payment": ("Yearly payment", 0, 100_000_000, False),
    "debt_to_income_ratio": ("Debt-to-income ratio", 0, 100, False),
    "payment_to_income_ratio": ("Payment-to-income ratio", 0, 100, False),
    "loan_to_income_ratio": ("Credit-to-income ratio", 0, 100, False),
}
CATEGORY_FIELDS = {
    "occupation_status": "Occupation status",
    "loan_intent": "Primary use",
}
REQUIRED_FIELDS = list(NUMERIC_FIELDS) + list(CATEGORY_FIELDS)


def _to_number(value) -> Optional[float]:
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, (int, float)):
        return None if math.isnan(value) or math.isinf(value) else float(value)
    text = str(value).strip().replace(",", "").replace("$", "")
    if text == "":
        return None
    try:
        number = float(text)
    except ValueError:
        return None
    return None if math.isnan(number) or math.isinf(number) else number


def _is_blank(value) -> bool:
    return value is None or (isinstance(value, str) and value.strip() == "")


class UserData:
    """Holds one applicant's validated information."""

    def __init__(self, form: Optional[Mapping] = None):
        self.values: Dict[str, float] = {}
        self.raw: Dict = dict(form or {})
        self.errors: Dict[str, str] = {}

    # ------------------------------------------------------------- validation
    def validateForm(self, form: Optional[Mapping] = None) -> bool:
        """Check that every required field is present, numeric and in range.
        Populates self.errors and self.values. Returns True if valid."""
        if form is not None:
            self.raw = dict(form)
        form = self.raw
        self.errors = {}
        self.values = {}

        for field, (label, low, high, integer) in NUMERIC_FIELDS.items():
            raw = form.get(field)
            if _is_blank(raw):
                self.errors[field] = f"{label} is required."
                continue
            number = _to_number(raw)
            if number is None:
                self.errors[field] = f"{label} must be a number."
            elif number < low or number > high:
                self.errors[field] = f"{label} must be between {low:,} and {high:,}."
            elif integer and number != int(number):
                self.errors[field] = f"{label} must be a whole number."
            else:
                self.values[field] = number

        for field, (label, low, high, _integer) in OPTIONAL_NUMERIC_FIELDS.items():
            raw = form.get(field)
            if _is_blank(raw):
                continue
            number = _to_number(raw)
            if number is None:
                self.errors[field] = f"{label} must be a number."
            elif number < low or number > high:
                self.errors[field] = f"{label} must be between {low:,} and {high:,}."
            else:
                self.values[field] = number

        for field, label in CATEGORY_FIELDS.items():
            raw = form.get(field)
            if _is_blank(raw):
                self.errors[field] = f"{label} is required."
                continue
            code = encode_category(field, raw)
            if code is None:
                self.errors[field] = f"Please choose a valid {label.lower()}."
            else:
                self.values[field] = code

        if self.errors:
            return False

        # SR-FR-1 Step 4: derive ratios the applicant did not enter directly.
        payment = self.values.get("required_payment",
                                  self.values["loan_amount"] / config.PAYMENT_YEARS)
        self.calculateDerivedRatios(self.values["annual_income"],
                                    self.values["current_debt"], payment,
                                    self.values["loan_amount"])
        return True

    def calculateDerivedRatios(self, income: float, debt: float, payment: float,
                               requested: Optional[float] = None) -> None:
        """debt_to_income = debt / income; payment_to_income = yearly payment / income;
        loan_to_income = requested / income. Ratios supplied directly are kept."""
        if income is None or income <= 0:
            raise ValueError("Annual income must be greater than zero.")
        self.values.setdefault("annual_income", float(income))
        self.values.setdefault("current_debt", float(debt))
        self.values["required_payment"] = float(payment)
        if "debt_to_income_ratio" not in self._explicit():
            self.values["debt_to_income_ratio"] = float(debt) / float(income)
        if "payment_to_income_ratio" not in self._explicit():
            self.values["payment_to_income_ratio"] = float(payment) / float(income)
        if requested is not None and "loan_to_income_ratio" not in self._explicit():
            self.values["loan_to_income_ratio"] = float(requested) / float(income)

    def _explicit(self):
        return {k for k in ("debt_to_income_ratio", "payment_to_income_ratio",
                            "loan_to_income_ratio") if not _is_blank(self.raw.get(k))}

    # ------------------------------------------------------------------ access
    def getFeatureValue(self, name: str) -> float:
        return self.values[name]

    def toFeatureMap(self, defaults: Optional[Mapping[str, float]] = None) -> Dict[str, float]:
        """All model features in training format. Optional fields left blank
        (e.g. interest rate) are filled with the stored training medians."""
        defaults = defaults or {}
        features = {}
        for f in config.FEATURES:
            if f in self.values:
                features[f] = float(self.values[f])
            elif f in defaults:
                features[f] = float(defaults[f])
            else:
                raise KeyError(f"No value available for feature '{f}'")
        return features

    def imputedFields(self, defaults: Optional[Mapping[str, float]] = None):
        return [f for f in config.FEATURES if f not in self.values and f in (defaults or {})]
