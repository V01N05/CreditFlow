"""Section 3 (system-wise tests 3.1 - 3.9) and Section 4 (NFR acceptance tests)."""

import csv
import gzip
import json
import time

import pytest

from creditflow import config
from creditflow.data_layer.dataset import ImputationError
from creditflow.data_layer.reference import ReferenceData
from creditflow.logic.controller import ApplicationController
from creditflow.logic.credit_limit import CreditLimitGenerator
from creditflow.logic.feedback import (COMPARISON_UNAVAILABLE, DISCLAIMER,
                                       NO_APPROVED_RECORDS, NO_RECOMMENDATIONS,
                                       FeedbackGenerator)
from creditflow.model.random_forest import RandomForest
from creditflow.model.training import train_model
from creditflow.ui.web import CreditFlowService, create_app


@pytest.fixture(scope="module")
def controller_factory(trained, reference):
    forest = trained["forest"]

    def make():
        return ApplicationController(forest, CreditLimitGenerator(reference),
                                     FeedbackGenerator(reference))
    return make


# --------------------------------------------------------------------------- 3.1
def test_3_1_training_pipeline_end_to_end(trained):
    forest, path = trained["forest"], trained["path"]
    assert forest.metadata["n_train"] == 17964
    assert forest.metadata["n_test"] == 4491
    assert len(forest.trees) == 100
    assert set(forest.medians) == set(config.FEATURES)  # one stored value per feature
    for key in ("accuracy", "precision", "recall", "f1", "confusion_matrix"):
        assert key in forest.validation
    assert all(t.depth() <= config.MAX_DEPTH for t in forest.trees)

    # The saved model holds every tree, the feature order, medians and validation.
    with gzip.open(path, "rt") as fh:
        saved = json.load(fh)
    assert len(saved["trees"]) == 100
    assert saved["features"] == config.FEATURES
    assert saved["validation"]["accuracy"] == forest.validation["accuracy"]

    # Reloading reproduces identical predictions without retraining.
    reloaded = RandomForest.load(path)
    import numpy as np
    X = np.random.default_rng(7).uniform(0, 1, size=(50, len(config.FEATURES))) * 1000
    assert (reloaded.predictBatch(X) == forest.predictBatch(X)).all()


def test_3_1_split_is_stratified(trained):
    rate = trained["forest"].metadata["approved_rate"]
    assert rate == pytest.approx(13770 / 22455, abs=0.001)


# --------------------------------------------------------------------------- 3.2
def test_3_2_imputation_error_aborts_without_overwriting_model(tmp_path):
    rows = list(csv.DictReader(open(config.DATA_PATH)))[:600]
    for row in rows:
        if row["loan_status"] == "1":
            row["savings_assets"] = ""
    bad_csv = tmp_path / "corrupt.csv"
    with open(bad_csv, "w", newline="") as fh:
        writer = csv.DictWriter(fh, fieldnames=rows[0].keys())
        writer.writeheader()
        writer.writerows(rows)

    model_path = tmp_path / "existing.json.gz"
    model_path.write_bytes(b"previous model")
    with pytest.raises(ImputationError, match="savings_assets"):
        train_model(bad_csv, model_path, n_trees=2, log=lambda _m: None)
    assert model_path.read_bytes() == b"previous model"


# --------------------------------------------------------------------------- 3.3
def test_3_3_valid_approved_path(controller_factory, cust100000):
    controller = controller_factory()
    result = controller.processSubmission(cust100000)
    assert result["status"] == "ok"
    assert result["applicant"]["debt_to_income_ratio"] == pytest.approx(0.423, abs=0.001)
    assert result["applicant"]["payment_to_income_ratio"] == pytest.approx(0.008, abs=0.001)
    assert result["approved_votes"] > 50
    assert result["prediction"] == 1 and controller.getCurrentPrediction() == 1
    assert "credit_limit" in result and "denial_report" not in result


# --------------------------------------------------------------------------- 3.4
def test_3_4_valid_denied_path(controller_factory, cust100005):
    result = controller_factory().processSubmission(cust100005)
    assert result["status"] == "ok"
    assert result["applicant"]["payment_to_income_ratio"] == pytest.approx(0.385, abs=0.001)
    assert result["approved_votes"] <= 50
    assert result["prediction"] == 0
    assert "denial_report" in result and "credit_limit" not in result


# --------------------------------------------------------------------------- 3.5
def test_3_5_invalid_form_loop(controller_factory):
    controller = controller_factory()
    result = controller.processSubmission({"annual_income": "abc", "credit_score": ""})
    assert result["status"] == "error"
    assert result["message"] == "refill form"
    assert "annual_income" in result["errors"] and "credit_score" in result["errors"]
    assert controller.getCurrentPrediction() is None


# --------------------------------------------------------------------------- 3.6
def test_3_6_credit_limit_with_limiting_factors(controller_factory, cust100000):
    result = controller_factory().routeToCreditLimit(1, _features(cust100000))
    assert result["credit_limit"] == 2100.0
    attributes = [f["attribute"] for f in result["limit_feedback"]]
    assert "debt_to_income_ratio" in attributes
    dti_item = next(f for f in result["limit_feedback"] if f["attribute"] == "debt_to_income_ratio")
    assert "42.3%" in dti_item["message"]
    # A more similar approved applicant with a higher limit was found for comparison.
    assert result["limit_neighbor"]["credit_limit"] > 2100.0


# --------------------------------------------------------------------------- 3.7
def test_3_7_optimal_profile_has_no_limiting_factors(reference):
    form = {"annual_income": 100000, "credit_score": 850, "debt_to_income_ratio": 0.05,
            "payment_to_income_ratio": 0.05, "savings_assets": 50000,
            "credit_history_years": 15, "defaults_on_file": 0,
            "delinquencies_last_2yrs": 0, "derogatory_marks": 0, "current_debt": 5000}
    gen = CreditLimitGenerator(reference)
    # 0.20 * 100,000 * 1.0 * 0.95 * 1.0 + 0.05 * 50,000 = 19,000 + 2,500 = 21,500.
    # (The Testing document lists $22,500, which does not match the SR-FR-2 formula.)
    assert gen.genCreditLimit(1, form) == 21500.0
    assert gen.limitFeedback(form) == []


# --------------------------------------------------------------------------- 3.8
def test_3_8_denial_multi_rule_report(reference, cust100005):
    report = FeedbackGenerator(reference).buildDenialReport(_features(cust100005))
    assert report["result"] == "Denied"
    assert [row["attribute"] for row in report["comparison"]] == config.COMPARISON_ATTRIBUTES
    assert FeedbackGenerator.triggeredRules(_features(cust100005)) == [1, 3, 6, 7]
    assert len(report["recommendations"]) == 4
    assert report["disclaimer"] == DISCLAIMER


def test_3_8_neighbor_is_true_nearest_approved(reference, cust100005):
    form = _features(cust100005)
    neighbor = reference.nearest(form)
    distances = reference.distances(form)
    assert neighbor["distance"] == pytest.approx(distances.min())
    assert neighbor["distance"] == pytest.approx(FeedbackGenerator.checkSimilarity(neighbor, form))


# --------------------------------------------------------------------------- 3.9
def test_3_9_empty_reference_and_no_rules():
    form = {"credit_score": 700, "debt_to_income_ratio": 0.25, "payment_to_income_ratio": 0.20,
            "defaults_on_file": 0, "delinquencies_last_2yrs": 0, "derogatory_marks": 0,
            "annual_income": 50000, "savings_assets": 5000, "current_debt": 12500,
            "credit_history_years": 8}
    report = FeedbackGenerator(ReferenceData.fromRecords([])).buildDenialReport(form)
    assert report["comparison"] is None
    assert report["comparison_message"] == NO_APPROVED_RECORDS
    assert report["recommendations"] == []
    assert report["no_recommendations_message"] == NO_RECOMMENDATIONS
    assert report["disclaimer"] == DISCLAIMER


def test_3_9_unreadable_reference_dataset(cust100005):
    report = FeedbackGenerator(ReferenceData.fromCsv("does_not_exist.csv")).buildDenialReport(
        _features(cust100005))
    assert report["comparison_message"] == COMPARISON_UNAVAILABLE
    assert len(report["recommendations"]) == 4  # still generated from applicant data


# ------------------------------------------------------------------------ NFR-01
def test_nfr_01_accuracy_at_least_90_percent(trained):
    v = trained["forest"].validation
    cm = v["confusion_matrix"]
    assert cm["tp"] + cm["tn"] + cm["fp"] + cm["fn"] == 4491
    assert v["correct"] >= 4042
    assert v["accuracy"] >= 0.90


# ------------------------------------------------------------------------ NFR-02
def test_nfr_02_response_time_under_30_seconds(trained, reference, cust100000, cust100005):
    service = CreditFlowService(forest=trained["forest"], reference=reference)
    client = create_app(service).test_client()
    worst = 0.0
    for i in range(100):
        form = cust100000 if i % 2 == 0 else cust100005
        start = time.perf_counter()
        response = client.post("/check", data={k: str(v) for k, v in form.items()})
        worst = max(worst, time.perf_counter() - start)
        assert response.status_code == 200
    assert worst <= 30.0


# ------------------------------------------------------------------- Web layer
@pytest.fixture(scope="module")
def client(trained, reference):
    service = CreditFlowService(forest=trained["forest"], reference=reference)
    return create_app(service).test_client()


def test_web_pages_render(client):
    assert b"Check my eligibility" in client.get("/").data
    assert b"Strong profile" in client.get("/?sample=strong").data
    model = client.get("/model")
    assert model.status_code == 200 and b"Confusion matrix" in model.data


def test_web_approved_and_denied_results(client, cust100000, cust100005):
    approved = client.post("/check", data={k: str(v) for k, v in cust100000.items()})
    assert b"likely approved" in approved.data and b"$2,100" in approved.data
    denied = client.post("/check", data={k: str(v) for k, v in cust100005.items()})
    body = denied.data.decode()
    assert "Application result: Denied" in body
    # SR-FR-3 Step 6 order: result, comparison, recommendations, disclaimer.
    order = [body.index(s) for s in ("Application result: Denied",
                                     "Comparison with similar approved applicant",
                                     "Improvement recommendations", "Disclaimer:")]
    assert order == sorted(order)
    assert "$32,015.00" in body and "38.5%" in body


def test_web_invalid_form_shows_refill_banner(client):
    response = client.post("/check", data={"annual_income": "abc", "credit_score": ""})
    assert response.status_code == 400
    assert b"Please refill the form" in response.data


def test_api_predict(client, cust100000):
    ok = client.post("/api/predict", json=cust100000)
    assert ok.status_code == 200 and ok.get_json()["prediction"] == 1
    bad = client.post("/api/predict", json={"credit_score": "x"})
    assert bad.status_code == 400 and bad.get_json()["message"] == "refill form"


# --------------------------------------------------------------------- helpers
def _features(form):
    from creditflow.logic.user_data import UserData
    user = UserData(form)
    assert user.validateForm()
    return user.toFeatureMap()
