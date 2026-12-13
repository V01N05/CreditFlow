"""ApplicationGUI: presentation helpers shared by the web interface.

Formatting rules (SR-FR-3 Step 6): money to two decimals, ratios as
percentages to one decimal, credit scores as whole numbers.
"""

from __future__ import annotations

from typing import Dict, List, Mapping, Optional

from .. import config


class ApplicationGUI:
    def __init__(self):
        self.error: Optional[str] = None
        self.errors: Dict[str, str] = {}
        self.feedback: List[str] = []

    # ------------------------------------------------------------ formatting
    @staticmethod
    def formatCurrency(value: float, decimals: int = 2) -> str:
        value = float(value)
        sign = "-" if value < 0 else ""
        return f"{sign}${abs(value):,.{decimals}f}"

    @staticmethod
    def formatPercentage(ratio: float) -> str:
        return f"{float(ratio) * 100:.1f}%"

    @staticmethod
    def formatCreditScore(score: float) -> str:
        return str(int(round(float(score))))

    @classmethod
    def formatValue(cls, attribute: str, value) -> str:
        kind = config.FEATURE_KINDS.get(attribute)
        if value is None:
            return "-"
        if kind == "money":
            return cls.formatCurrency(value)
        if kind == "ratio":
            return cls.formatPercentage(value)
        if kind == "score":
            return cls.formatCreditScore(value)
        if kind == "years":
            return f"{float(value):.1f} yrs"
        if attribute in config.CATEGORICAL_FEATURES:
            return config.CATEGORICAL_FEATURES[attribute][int(value)]
        if float(value).is_integer():
            return str(int(value))
        return f"{float(value):,.2f}"

    # --------------------------------------------------------------- display
    def Error(self, errorMessage: str, errors: Optional[Mapping[str, str]] = None) -> Dict:
        """Record an error banner for an invalid submission ("refill form")."""
        self.error = errorMessage
        self.errors = dict(errors or {})
        return {"banner": errorMessage, "fields": self.errors}

    def display(self, feedback: List[str]) -> List[str]:
        """Store the list of feedback lines to be rendered."""
        self.feedback = list(feedback)
        return self.feedback
