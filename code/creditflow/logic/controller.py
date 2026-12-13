"""ApplicationController: routes one submission through SR-FR-1 and then SR-FR-2
(Approved) or SR-FR-3 (Denied) without retraining or re-running the forest."""

from __future__ import annotations

import time
from typing import Dict, Mapping, Optional

from .. import config
from .credit_limit import CreditLimitGenerator
from .feedback import FeedbackGenerator
from .user_data import UserData

REFILL_FORM = "refill form"


class ApplicationController:
    def __init__(self, forest, creditLimitGenerator: CreditLimitGenerator,
                 feedbackGenerator: FeedbackGenerator):
        self.forest = forest
        self.creditLimitGenerator = creditLimitGenerator
        self.feedbackGenerator = feedbackGenerator
        self.currentPrediction: Optional[int] = None
        self.currentVotes: Optional[int] = None

    def getCurrentPrediction(self) -> Optional[int]:
        return self.currentPrediction

    def processSubmission(self, form: Mapping) -> Dict:
        started = time.perf_counter()
        user = UserData(form)
        if not user.validateForm():
            # Invalid form: never invoke the Random Forest.
            self.currentPrediction = None
            return {"status": "error", "message": REFILL_FORM, "errors": user.errors}

        medians = getattr(self.forest, "medians", {}) or {}
        features = user.toFeatureMap(medians)

        votes = self.forest.getVotes(features)
        prediction = self.forest.countClassifications(votes)
        self.currentPrediction = prediction
        self.currentVotes = int(sum(votes))

        result: Dict = {
            "status": "ok",
            "prediction": prediction,
            "approved_votes": self.currentVotes,
            "n_trees": len(votes),
            "applicant": features,
            "imputed_fields": user.imputedFields(medians),
        }
        if prediction == 1:
            result.update(self.routeToCreditLimit(prediction, features))
        else:
            result.update(self.routeToDenialFeedback(prediction, features))
        result["elapsed_ms"] = (time.perf_counter() - started) * 1000.0
        return result

    def routeToCreditLimit(self, prediction: int, form: Mapping) -> Dict:
        """SR-FR-2: credit limit + limit-improvement feedback."""
        limit = self.creditLimitGenerator.genCreditLimit(prediction, form)
        out: Dict = {"credit_limit": limit}
        breakdown = getattr(self.creditLimitGenerator, "calculateBreakdown", None)
        if callable(breakdown):
            out["limit_breakdown"] = breakdown(form)
        finder = getattr(self.creditLimitGenerator, "findHigherLimitNeighbor", None)
        neighbor = finder(form, limit) if callable(finder) else None
        feedback = getattr(self.creditLimitGenerator, "limitFeedback", None)
        out["limit_feedback"] = feedback(form, neighbor) if callable(feedback) else []
        if isinstance(neighbor, dict):
            out["limit_neighbor"] = {
                "credit_limit": neighbor.get("credit_limit"),
                "rows": [
                    {"attribute": a, "label": config.FEATURE_LABELS[a],
                     "applicant": float(form[a]), "approved": float(neighbor[a])}
                    for a in ("credit_score", "annual_income", "current_debt",
                              "debt_to_income_ratio", "credit_history_years",
                              "savings_assets")
                ],
            }
        return out

    def routeToDenialFeedback(self, prediction: int, form: Mapping) -> Dict:
        """SR-FR-3: nearest approved comparison + rule-based recommendations."""
        return {"denial_report": self.feedbackGenerator.buildDenialReport(form)}
