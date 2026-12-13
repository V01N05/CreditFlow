"""CreditLimitGenerator: SR-FR-2 credit-limit formula and limit-improvement feedback."""

from __future__ import annotations

import math
from typing import Dict, List, Mapping, Optional

import numpy as np

from ..data_layer.reference import SIMILARITY_ATTRIBUTES, STATUS_OK, ReferenceData

LIMIT_FLOOR = 500.0
LIMIT_CEILING = 30_000.0
INCOME_CAP_RATE = 0.35

# Thresholds used to decide which attributes are restricting the limit.
GOOD_SCORE = 740
GOOD_DTI = 0.20
GOOD_PTI = 0.30
GOOD_HISTORY_YEARS = 5
GOOD_SAVINGS_RATE = 0.05


class CreditLimitGenerator:
    def __init__(self, reference: Optional[ReferenceData] = None):
        self.reference = reference
        self._reference_limits: Optional[np.ndarray] = None

    # ---------------------------------------------------------------- formula
    @staticmethod
    def clamp(value: float, minVal: float, maxVal: float) -> float:
        if value < minVal:
            return minVal
        if value > maxVal:
            return maxVal
        return value

    @staticmethod
    def roundToHundred(value: float) -> float:
        """Round half up to the nearest $100 (avoids Python's banker's rounding)."""
        return math.floor(value / 100.0 + 0.5) * 100.0

    def calculateBreakdown(self, form: Mapping) -> Dict[str, float]:
        income = float(form["annual_income"])
        score_factor = self.clamp((float(form["credit_score"]) - 300) / 550, 0.40, 1.00)
        debt_factor = self.clamp(1 - float(form["debt_to_income_ratio"]), 0.50, 1.00)
        history_factor = self.clamp(
            1
            - 0.15 * float(form["defaults_on_file"])
            - 0.05 * float(form["delinquencies_last_2yrs"])
            - 0.10 * float(form["derogatory_marks"]),
            0.50, 1.00,
        )
        base = 0.20 * income * score_factor * debt_factor * history_factor
        savings_bonus = 0.05 * float(form["savings_assets"])
        raw = base + savings_bonus
        ceiling = min(LIMIT_CEILING, INCOME_CAP_RATE * income)
        clamped = self.clamp(raw, LIMIT_FLOOR, ceiling)
        return {
            "score_factor": score_factor,
            "debt_factor": debt_factor,
            "history_factor": history_factor,
            "base": base,
            "savings_bonus": savings_bonus,
            "raw_limit": raw,
            "ceiling": ceiling,
            "floor": LIMIT_FLOOR,
            "limit": self.roundToHundred(clamped),
            "at_ceiling": raw >= ceiling,
            "at_floor": raw <= LIMIT_FLOOR,
        }

    def genCreditLimit(self, prediction: int, form: Mapping) -> float:
        """Credit limit for an Approved (1) applicant, rounded to the nearest $100."""
        if prediction != 1:
            raise ValueError("A credit limit is only generated for Approved (1) applicants.")
        return self.calculateBreakdown(form)["limit"]

    # --------------------------------------------------------------- feedback
    def _limits_for_reference(self) -> np.ndarray:
        if self._reference_limits is None:
            ref = self.reference
            cols = {a: ref.values[:, j] for j, a in enumerate(SIMILARITY_ATTRIBUTES)}
            income = cols["annual_income"]
            sf = np.clip((cols["credit_score"] - 300) / 550, 0.40, 1.00)
            df = np.clip(1 - cols["debt_to_income_ratio"], 0.50, 1.00)
            hf = np.clip(1 - 0.15 * cols["defaults_on_file"]
                         - 0.05 * cols["delinquencies_last_2yrs"]
                         - 0.10 * cols["derogatory_marks"], 0.50, 1.00)
            raw = 0.20 * income * sf * df * hf + 0.05 * cols["savings_assets"]
            ceiling = np.minimum(LIMIT_CEILING, INCOME_CAP_RATE * income)
            clamped = np.minimum(np.maximum(raw, LIMIT_FLOOR), ceiling)
            self._reference_limits = np.floor(clamped / 100.0 + 0.5) * 100.0
        return self._reference_limits

    def findHigherLimitNeighbor(self, form: Mapping, limit: float) -> Optional[dict]:
        """Most similar approved applicant whose formula limit is higher (SR-FR-2 Step 6)."""
        if self.reference is None or self.reference.status != STATUS_OK:
            return None
        mask = self._limits_for_reference() > limit
        neighbor = self.reference.nearest(dict(form), mask=mask)
        if neighbor is not None:
            neighbor["credit_limit"] = self.calculateBreakdown(neighbor)["limit"]
        return neighbor

    def limitFeedback(self, form: Mapping, neighbor: Optional[Mapping] = None) -> List[Dict]:
        """Identify the attributes that are restricting the calculated limit
        (SR-FR-2 Steps 5-8). Each item: attribute, title, message."""
        items: List[Dict] = []
        score = float(form["credit_score"])
        dti = float(form["debt_to_income_ratio"])
        pti = float(form.get("payment_to_income_ratio", 0.0))
        history = float(form.get("credit_history_years", 0.0))
        income = float(form["annual_income"])
        savings = float(form["savings_assets"])

        def add(attribute, title, message):
            entry = {"attribute": attribute, "title": title, "message": message}
            if neighbor is not None and attribute in neighbor:
                entry["neighbor_value"] = neighbor[attribute]
            entry["applicant_value"] = form.get(attribute)
            items.append(entry)

        if score < GOOD_SCORE:
            add("credit_score", "Raise your credit score",
                f"A score of {int(round(score))} reduces your limit. Scores of {GOOD_SCORE}+ "
                "earn a much larger multiplier - pay on time and keep card balances low.")
        if dti > GOOD_DTI:
            add("debt_to_income_ratio", "Lower your debt relative to income",
                f"Your current debt equals {dti * 100:.1f}% of your income. Paying it down "
                f"below {GOOD_DTI * 100:.0f}% would raise your limit.")
        if pti > GOOD_PTI:
            add("payment_to_income_ratio", "Reduce payment obligations",
                f"Expected payments take {pti * 100:.1f}% of your income. Requesting a smaller "
                "amount or increasing income lowers this ratio.")
        if float(form["defaults_on_file"]) > 0:
            add("defaults_on_file", "Resolve defaults on file",
                "A default on file cuts 15% from your limit multiplier. Resolving it helps most.")
        if float(form["delinquencies_last_2yrs"]) > 0:
            add("delinquencies_last_2yrs", "Avoid late payments",
                "Each recent delinquency cuts 5% from your limit multiplier. They age off over time.")
        if float(form["derogatory_marks"]) > 0:
            add("derogatory_marks", "Address derogatory marks",
                "Each derogatory mark cuts 10% from your limit multiplier. Check your report for errors.")
        if history < GOOD_HISTORY_YEARS:
            add("credit_history_years", "Build a longer credit history",
                f"{history:.1f} years of history is limited. Keeping accounts open in good standing "
                "lengthens it.")
        if income > 0 and savings / income < GOOD_SAVINGS_RATE:
            add("savings_assets", "Grow your savings",
                "5% of your savings is added directly to your limit, and savings show stability.")
        return items
