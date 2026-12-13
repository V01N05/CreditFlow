"""Section 2 of the Testing document: unit & component tests (Test Cases 2.0 - 2.13)."""

from unittest import mock

import numpy as np
import pytest

from creditflow import config
from creditflow.data_layer.dataset import DataSet, DataTable, ImputationError
from creditflow.logic.controller import REFILL_FORM, ApplicationController
from creditflow.logic.credit_limit import CreditLimitGenerator
from creditflow.logic.feedback import FeedbackGenerator
from creditflow.logic.user_data import UserData
from creditflow.model.decision_tree import DecisionTree
from creditflow.model.nodes import InternalNode, LeafNode
from creditflow.model.random_forest import RandomForest
from creditflow.ui.gui import ApplicationGUI


# --------------------------------------------------------------------------- 2.0
def test_2_0_dataset_reads_valid_file():
    """EP valid file partition: 22,455 rows and 20 columns."""
    table = DataSet().readFile(str(config.DATA_PATH))
    assert table.getRows().__len__() == 22455
    assert len(table.getColumns()) == 20


# --------------------------------------------------------------------------- 2.1
def test_2_1_dataset_missing_file_raises_controlled_exception():
    with pytest.raises(FileNotFoundError):
        DataSet().readFile("Missing_File.csv")


# --------------------------------------------------------------------------- 2.2
def test_2_2_imputation_uses_only_approved_training_records():
    train = DataTable([
        {"credit_score": 680, "loan_status": 1},
        {"credit_score": 720, "loan_status": 1},
        {"credit_score": None, "loan_status": 1},
        {"credit_score": 400, "loan_status": 0},
    ])
    test = DataTable([{"credit_score": None, "loan_status": 0}])
    imputed_train, imputed_test, medians = DataTable.imputeMissingValues(train, test)

    assert medians["credit_score"] == pytest.approx(700)  # median of {680, 720}
    assert imputed_train.getRow(2)["credit_score"] == pytest.approx(700, abs=0.001)
    assert imputed_test.getRow(0)["credit_score"] == pytest.approx(700, abs=0.001)
    # Non-missing values are untouched, and the inputs are not mutated.
    assert imputed_train.getRow(3)["credit_score"] == 400
    assert train.getRow(2)["credit_score"] is None


# --------------------------------------------------------------------------- 2.3
def test_2_3_imputation_error_when_no_approved_values():
    train = DataTable([
        {"annual_income": None, "loan_status": 1},
        {"annual_income": None, "loan_status": 1},
        {"annual_income": 50000, "loan_status": 0},  # denied values must not be used
    ])
    test = DataTable([{"annual_income": None, "loan_status": 1}])
    with pytest.raises(ImputationError, match="IMPUTATION_ERROR"):
        DataTable.imputeMissingValues(train, test)


# --------------------------------------------------------------------------- 2.4
def test_2_4_internal_node_threshold_boundary():
    node = InternalNode("credit_score", 650.0, LeafNode(0), LeafNode(1))
    assert node.isLeaf() is False
    assert node.evaluate({"credit_score": 649}) == 0  # just below -> left
    assert node.evaluate({"credit_score": 650}) == 0  # exact boundary -> left (<=)
    assert node.evaluate({"credit_score": 651}) == 1  # just above -> right

    table = DataTable([{"credit_score": v, "loan_status": 0} for v in (649, 650, 651)])
    table1, table2 = InternalNode.split(table, "credit_score", 650.0)
    assert [r["credit_score"] for r in table1.getRows()] == [649, 650]
    assert [r["credit_score"] for r in table2.getRows()] == [651]


# --------------------------------------------------------------------------- 2.5
def test_2_5_leaf_majority_tie_is_denied():
    tied = DataTable([{"loan_status": 1}] * 3 + [{"loan_status": 0}] * 3)
    assert LeafNode.majorityClass(tied) == 0
    leaf = LeafNode(LeafNode.majorityClass(tied))
    assert leaf.isLeaf() is True
    assert leaf.evaluate({"credit_score": 800}) == 0
    # Neighbouring partitions: a clear majority wins.
    assert LeafNode.majorityClass([1, 1, 0]) == 1
    assert LeafNode.majorityClass([1, 0, 0]) == 0


def test_2_5_leaf_rejects_invalid_classification():
    with pytest.raises(ValueError):
        LeafNode(2)


# --------------------------------------------------------------------------- 2.6
def test_2_6_gini_and_stopping_conditions():
    tree = DecisionTree(rng=np.random.default_rng(42))
    table_a = DataTable([{"credit_score": 600 + i, "loan_status": 1} for i in range(4)])
    table_b = DataTable([{"credit_score": 600 + i, "loan_status": i % 2} for i in range(4)])
    table_c = DataTable([{"credit_score": 600 + i, "loan_status": i % 2} for i in range(3)])

    assert tree.calculateGiniImpurity(table_a) == pytest.approx(0.0, abs=1e-4)
    assert tree.decisionMaker(table_a, "loan_status") == (None, None)  # pure node
    assert tree.calculateGiniImpurity(table_b) == pytest.approx(0.50, abs=1e-4)
    assert tree.decisionMaker(table_c, "loan_status")[0] is None       # size < 4


def test_2_6_decision_maker_finds_perfect_split():
    """On separable data the best threshold is the midpoint between classes."""
    tree = DecisionTree(rng=np.random.default_rng(0), features=["credit_score"],
                        features_per_node=1)
    rows = [{"credit_score": s, "loan_status": int(s > 650)}
            for s in (600, 610, 620, 640, 660, 680, 700, 720)]
    attribute, threshold = tree.decisionMaker(DataTable(rows), "loan_status")
    assert attribute == "credit_score"
    assert threshold == pytest.approx(650.0)  # (640 + 660) / 2


def test_2_6_decision_maker_requires_two_records_per_child():
    """Only split possible would leave 1 record in a child -> no split."""
    tree = DecisionTree(rng=np.random.default_rng(0), features=["credit_score"],
                        features_per_node=1)
    rows = [{"credit_score": 600, "loan_status": 0}] + [
        {"credit_score": 700, "loan_status": 1}, {"credit_score": 700, "loan_status": 0},
        {"credit_score": 700, "loan_status": 1}]
    assert tree.decisionMaker(DataTable(rows), "loan_status") == (None, None)


def test_2_6_create_tree_respects_max_depth():
    rng = np.random.default_rng(1)
    X = rng.normal(size=(300, len(config.FEATURES)))
    y = rng.integers(0, 2, size=300)  # pure noise -> deep tree without a cap
    tree = DecisionTree(rng=np.random.default_rng(1), max_depth=3).fit(X, y)
    assert tree.root.depth() <= 3


# --------------------------------------------------------------------------- 2.7
def test_2_7_majority_voting_boundary():
    votes49 = [1] * 49 + [0] * 51
    votes50 = [1] * 50 + [0] * 50
    votes51 = [1] * 51 + [0] * 49
    assert RandomForest.countClassifications(votes49) == 0
    assert RandomForest.countClassifications(votes50) == 0  # tie -> Denied
    assert RandomForest.countClassifications(votes51) == 1


# --------------------------------------------------------------------------- 2.8
def test_2_8_form_validation_and_derived_ratios(cust100000):
    user = UserData()
    assert user.validateForm(cust100000) is True
    assert user.getFeatureValue("debt_to_income_ratio") == pytest.approx(0.423, abs=0.001)

    ratios = UserData()
    ratios.calculateDerivedRatios(25579.0, 10820.0, 204.632)
    assert ratios.getFeatureValue("debt_to_income_ratio") == pytest.approx(0.423, abs=0.001)
    assert ratios.getFeatureValue("payment_to_income_ratio") == pytest.approx(0.008, abs=0.001)

    negative_score = dict(cust100000, credit_score=-50)
    missing_income = dict(cust100000, annual_income=None)
    assert UserData().validateForm(negative_score) is False
    assert UserData().validateForm(missing_income) is False


@pytest.mark.parametrize("field, value, ok", [
    ("credit_score", 299, False), ("credit_score", 300, True),
    ("credit_score", 850, True), ("credit_score", 851, False),
    ("credit_score", 700.5, False), ("defaults_on_file", 2, False),
    ("annual_income", 0, False), ("annual_income", "abc", False),
    ("occupation_status", "Astronaut", False), ("interest_rate", "", True),
    ("annual_income", "85,000", True),
])
def test_2_8_validation_boundaries(cust100000, field, value, ok):
    assert UserData().validateForm(dict(cust100000, **{field: value})) is ok


# --------------------------------------------------------------------------- 2.9
def _controller(prediction):
    forest = mock.Mock()
    forest.medians = {}
    forest.getVotes.return_value = [prediction] * 100
    forest.countClassifications.side_effect = RandomForest.countClassifications
    limit_gen = mock.Mock()
    limit_gen.genCreditLimit.return_value = 2100.0
    limit_gen.findHigherLimitNeighbor.return_value = None
    limit_gen.limitFeedback.return_value = []
    feedback_gen = mock.Mock()
    feedback_gen.buildDenialReport.return_value = {"recommendations": []}
    return ApplicationController(forest, limit_gen, feedback_gen), forest, limit_gen, feedback_gen


def test_2_9_controller_routes_approved_to_credit_limit(cust100000):
    controller, forest, limit_gen, feedback_gen = _controller(1)
    controller.processSubmission(cust100000)
    assert controller.getCurrentPrediction() == 1
    limit_gen.genCreditLimit.assert_called_once()
    assert limit_gen.genCreditLimit.call_args[0][0] == 1
    feedback_gen.buildDenialReport.assert_not_called()
    forest.getVotes.assert_called_once()  # the forest runs exactly once


def test_2_9_controller_routes_denied_to_feedback(cust100005):
    controller, forest, limit_gen, feedback_gen = _controller(0)
    controller.processSubmission(cust100005)
    assert controller.getCurrentPrediction() == 0
    feedback_gen.buildDenialReport.assert_called_once()
    limit_gen.genCreditLimit.assert_not_called()
    forest.getVotes.assert_called_once()


def test_2_9_controller_invalid_form_never_calls_forest():
    controller, forest, _, _ = _controller(1)
    result = controller.processSubmission({"annual_income": "abc", "credit_score": ""})
    assert result["status"] == "error" and result["message"] == REFILL_FORM
    forest.getVotes.assert_not_called()


# -------------------------------------------------------------------------- 2.10
@pytest.mark.parametrize("value, expected", [(0.3, 0.4), (0.4, 0.4), (0.7, 0.7), (1.0, 1.0), (1.2, 1.0)])
def test_2_10_clamp_boundaries(value, expected):
    assert CreditLimitGenerator.clamp(value, 0.4, 1.0) == expected


def test_2_10_credit_limit_formula():
    gen = CreditLimitGenerator()
    standard = {"annual_income": 25579, "credit_score": 692, "debt_to_income_ratio": 0.423,
                "savings_assets": 895, "defaults_on_file": 0, "delinquencies_last_2yrs": 0,
                "derogatory_marks": 0}
    floor = {"annual_income": 5000, "credit_score": 300, "debt_to_income_ratio": 0.70,
             "savings_assets": 0, "defaults_on_file": 1, "delinquencies_last_2yrs": 4,
             "derogatory_marks": 3}
    cap = {"annual_income": 250000, "credit_score": 850, "debt_to_income_ratio": 0.0,
           "savings_assets": 300000, "defaults_on_file": 0, "delinquencies_last_2yrs": 0,
           "derogatory_marks": 0}

    b = gen.calculateBreakdown(standard)
    assert b["score_factor"] == pytest.approx(0.7127, abs=1e-4)
    assert b["debt_factor"] == pytest.approx(0.5770, abs=1e-4)
    assert b["history_factor"] == pytest.approx(1.0)
    assert b["raw_limit"] == pytest.approx(2148.59, abs=0.01)
    assert gen.genCreditLimit(1, standard) == pytest.approx(2100.0, abs=0.01)

    fb = gen.calculateBreakdown(floor)
    assert (fb["score_factor"], fb["debt_factor"], fb["history_factor"]) == (0.4, 0.5, 0.5)
    assert fb["raw_limit"] == pytest.approx(100.0)
    assert gen.genCreditLimit(1, floor) == pytest.approx(500.0, abs=0.01)

    assert gen.calculateBreakdown(cap)["raw_limit"] == pytest.approx(65000.0)
    assert gen.genCreditLimit(1, cap) == pytest.approx(30000.0, abs=0.01)


def test_2_10_credit_limit_rounds_half_up_and_requires_approval():
    assert CreditLimitGenerator.roundToHundred(2150) == 2200  # not banker's rounding
    assert CreditLimitGenerator.roundToHundred(2149.99) == 2100
    with pytest.raises(ValueError):
        CreditLimitGenerator().genCreditLimit(0, {})


# -------------------------------------------------------------------------- 2.11
def _approved(cid, **overrides):
    base = {"customer_id": cid, "loan_status": 1, "product_type": "Credit Card",
            "credit_score": 690, "annual_income": 40000, "current_debt": 5000,
            "debt_to_income_ratio": 0.125, "payment_to_income_ratio": 0.10,
            "savings_assets": 3000, "credit_history_years": 6, "defaults_on_file": 0,
            "delinquencies_last_2yrs": 0, "derogatory_marks": 0}
    base.update(overrides)
    return base


BOUNDARY_FORM = {
    "credit_score": 669, "debt_to_income_ratio": 0.36, "payment_to_income_ratio": 0.31,
    "defaults_on_file": 1, "delinquencies_last_2yrs": 0, "derogatory_marks": 2,
    "annual_income": 40000, "savings_assets": 1500, "current_debt": 14400,
    "credit_history_years": 6,
}


def test_2_11_similarity_distance():
    form = dict(BOUNDARY_FORM)
    case = dict(form)
    assert FeedbackGenerator.checkSimilarity(case, form) == 0.0
    case["credit_score"] = form["credit_score"] + 50        # 0.5 of the 100 scale
    case["annual_income"] = form["annual_income"] + 500000  # capped at 1.0
    assert FeedbackGenerator.checkSimilarity(case, form) == pytest.approx(0.15)


def test_2_11_nearest_neighbor_tie_breaks_on_customer_id():
    tied = [{"customer_id": "CUST100010", "distance": 0.1250},
            {"customer_id": "CUST100002", "distance": 0.1250}]
    assert FeedbackGenerator.selectNearestNeighbor(tied)["customer_id"] == "CUST100002"

    # Same check with distances computed from the form.
    a, b = _approved("CUST100010"), _approved("CUST100002")
    chosen = FeedbackGenerator.selectNearestNeighbor([a, b], BOUNDARY_FORM)
    assert chosen["customer_id"] == "CUST100002"


def test_2_11_rule_boundaries_produce_five_recommendations():
    recs = FeedbackGenerator.generateFeedback(BOUNDARY_FORM, None)
    assert len(recs) == 5
    assert FeedbackGenerator.triggeredRules(BOUNDARY_FORM) == [1, 3, 4, 6, 7]
    assert recs[0].startswith("Improve your credit score")
    assert recs[-1].startswith("Your reported savings")
    assert not any("debt-to-income" in r for r in recs)        # Rule 2 not triggered at 0.36
    assert not any("late or delinquent" in r for r in recs)    # Rule 5 not triggered at 0


def test_2_11_no_rules_triggered_returns_empty_list():
    clean = dict(BOUNDARY_FORM, credit_score=670, payment_to_income_ratio=0.30,
                 defaults_on_file=0, derogatory_marks=0, savings_assets=2000)
    assert FeedbackGenerator.generateFeedback(clean) == []


# -------------------------------------------------------------------------- 2.12
def test_2_12_gui_output_formatting():
    gui = ApplicationGUI()
    assert gui.formatCurrency(32015) == "$32,015.00"
    assert gui.formatPercentage(0.035) == "3.5%"
    assert gui.formatCreditScore(570) == "570"
    assert gui.formatValue("credit_history_years", 7.3) == "7.3 yrs"
    assert gui.formatValue("occupation_status", 2) == "Student"


# -------------------------------------------------------------------------- 2.13
def test_2_13_gui_error_display():
    gui = ApplicationGUI()
    banner = gui.Error("refill form", {"annual_income": "Annual income must be a number."})
    assert banner["banner"] == "refill form" and gui.error == "refill form"
    assert "annual_income" in banner["fields"]
    assert gui.formatCreditScore(570.0) == "570"
    assert gui.display(["a", "b"]) == ["a", "b"]
