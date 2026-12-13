"""FeedbackGenerator: SR-FR-3 denial improvement recommendations."""

from __future__ import annotations

from typing import Dict, List, Mapping, Optional, Sequence

from .. import config
from ..data_layer.reference import (STATUS_EMPTY, STATUS_OK, STATUS_UNAVAILABLE,
                                    ReferenceData)

RULES = [
    ("credit_score",
     lambda f: float(f["credit_score"]) < 670,
     "Improve your credit score by making payments on time and maintaining responsible credit usage."),
    ("debt_to_income_ratio",
     lambda f: float(f["debt_to_income_ratio"]) > 0.36,
     "Your debt-to-income ratio exceeds 36%. Consider reducing your outstanding debt relative to your income."),
    ("payment_to_income_ratio",
     lambda f: float(f["payment_to_income_ratio"]) > 0.30,
     "Your payment-to-income ratio exceeds 30%. Consider reducing recurring debt payments relative to your income."),
    ("defaults_on_file",
     lambda f: float(f["defaults_on_file"]) == 1,
     "Your credit history contains a recorded default. Resolve any outstanding defaulted obligations "
     "where possible and maintain consistent payment behavior."),
    ("delinquencies_last_2yrs",
     lambda f: float(f["delinquencies_last_2yrs"]) > 0,
     "Your credit history contains late or delinquent payments within the last two years. Make future "
     "payments on time to establish a more consistent payment history."),
    ("derogatory_marks",
     lambda f: float(f["derogatory_marks"]) > 0,
     "Your credit history contains derogatory marks. Review your credit reports for errors and address "
     "outstanding negative credit obligations where possible."),
    ("savings_assets",
     lambda f: float(f["annual_income"]) > 0
     and float(f["savings_assets"]) / float(f["annual_income"]) < 0.05,
     "Your reported savings are less than 5% of your annual income. Consider building savings to "
     "improve your financial stability."),
]

NO_RECOMMENDATIONS = "No specific improvement recommendations were identified using the current evaluation rules."
NO_APPROVED_RECORDS = "No approved credit card comparison record is available."
COMPARISON_UNAVAILABLE = "Approved applicant comparison is unavailable."
DISCLAIMER = ("These recommendations are informational and do not guarantee approval. The comparison "
              "applicant's approval does not establish that changing any particular attribute will "
              "result in approval.")


class FeedbackGenerator:
    def __init__(self, reference: Optional[ReferenceData] = None):
        self.reference = reference

    # ----------------------------------------------------------- similarity
    @staticmethod
    def checkSimilarity(caseRecord: Mapping, form: Mapping) -> float:
        """Normalised distance over the ten attributes (SR-FR-3 Step 2)."""
        total = 0.0
        for attribute, scale in config.SIMILARITY_SCALES.items():
            diff = abs(float(form[attribute]) - float(caseRecord[attribute])) / scale
            total += min(1.0, diff)
        return total / len(config.SIMILARITY_SCALES)

    @classmethod
    def selectNearestNeighbor(cls, candidates: Sequence[Mapping],
                              form: Optional[Mapping] = None) -> Optional[Mapping]:
        """Smallest distance wins; ties go to the lexicographically smallest customer_id.
        If `form` is omitted each candidate must already carry a 'distance'."""
        best, best_key = None, None
        for candidate in candidates:
            distance = (cls.checkSimilarity(candidate, form) if form is not None
                        else float(candidate["distance"]))
            key = (round(distance, 12), str(candidate[config.ID_COLUMN]))
            if best_key is None or key < best_key:
                best, best_key = candidate, key
        return best

    # ------------------------------------------------------ recommendations
    @staticmethod
    def generateFeedback(form: Mapping, neighbor: Optional[Mapping] = None) -> List[str]:
        """Evaluate the seven rules in order; every satisfied rule adds one message.
        The neighbour is informational only and never changes the thresholds."""
        recommendations: List[str] = []
        for _attribute, condition, message in RULES:
            if condition(form) and message not in recommendations:
                recommendations.append(message)
        return recommendations

    @staticmethod
    def triggeredRules(form: Mapping) -> List[int]:
        return [i + 1 for i, (_a, cond, _m) in enumerate(RULES) if cond(form)]

    # --------------------------------------------------------------- report
    def buildDenialReport(self, form: Mapping) -> Dict:
        """Sections in display order: result, comparison, recommendations, disclaimer."""
        report: Dict = {"result": "Denied", "comparison": None, "comparison_message": None}

        status = self.reference.status if self.reference is not None else STATUS_UNAVAILABLE
        neighbor = None
        if status == STATUS_EMPTY:
            report["comparison_message"] = NO_APPROVED_RECORDS
        elif status != STATUS_OK:
            report["comparison_message"] = COMPARISON_UNAVAILABLE
        else:
            neighbor = self.reference.nearest(dict(form))
            if neighbor is None:
                report["comparison_message"] = NO_APPROVED_RECORDS
            else:
                report["comparison"] = [
                    {"attribute": a, "label": config.FEATURE_LABELS[a],
                     "applicant": float(form[a]), "approved": float(neighbor[a])}
                    for a in config.COMPARISON_ATTRIBUTES
                ]
                report["neighbor_distance"] = neighbor["distance"]

        recommendations = self.generateFeedback(form, neighbor)
        report["recommendations"] = recommendations
        report["no_recommendations_message"] = None if recommendations else NO_RECOMMENDATIONS
        report["triggered_rules"] = self.triggeredRules(form)
        report["disclaimer"] = DISCLAIMER
        return report
