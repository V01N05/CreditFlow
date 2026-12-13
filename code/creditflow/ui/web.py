"""Flask web interface for CreditFlow (User Interface layer).

The UI only talks to the ApplicationController; it never reads the training
dataset or the model file directly (layered architecture, security goal).
"""

from __future__ import annotations

import os
import secrets
import threading
import time
from pathlib import Path
from typing import Dict, Optional

from flask import Flask, jsonify, redirect, render_template, request, session, url_for

from .. import config
from ..data_layer.reference import ReferenceData
from ..logic.controller import REFILL_FORM, ApplicationController
from ..logic.credit_limit import CreditLimitGenerator
from ..logic.feedback import FeedbackGenerator
from ..logic.user_data import CATEGORY_FIELDS, NUMERIC_FIELDS, OPTIONAL_NUMERIC_FIELDS
from ..model.random_forest import RandomForest
from .gui import ApplicationGUI

FORM_FIELDS = list(NUMERIC_FIELDS) + list(CATEGORY_FIELDS) + ["interest_rate"]

SAMPLES: Dict[str, Dict[str, str]] = {
    "strong": {
        "age": "34", "occupation_status": "Employed", "years_employed": "8",
        "annual_income": "85000", "savings_assets": "15000", "current_debt": "12000",
        "credit_score": "745", "credit_history_years": "10", "defaults_on_file": "0",
        "delinquencies_last_2yrs": "0", "derogatory_marks": "0",
        "loan_amount": "5000", "loan_intent": "Personal", "interest_rate": "",
    },
    # CUST100005 from the dataset (denied).
    "risky": {
        "age": "32", "occupation_status": "Employed", "years_employed": "13.4",
        "annual_income": "32015", "savings_assets": "253", "current_debt": "1120",
        "credit_score": "570", "credit_history_years": "7.3", "defaults_on_file": "0",
        "delinquencies_last_2yrs": "0", "derogatory_marks": "2",
        "loan_amount": "37000", "loan_intent": "Personal", "interest_rate": "",
    },
}


class CreditFlowService:
    """Loads the trained model once (SR-FR-0 Step 31) and serves predictions."""

    def __init__(self, model_path=config.MODEL_PATH, data_path=config.DATA_PATH,
                 forest: Optional[RandomForest] = None,
                 reference: Optional[ReferenceData] = None):
        if forest is None:
            if not Path(model_path).exists():
                # First start: train once during initialisation.
                from ..model.training import train_model
                forest = train_model(data_path, model_path)
            else:
                forest = RandomForest.load(model_path)
        self.forest = forest
        self.reference = reference if reference is not None else ReferenceData.fromCsv(data_path)
        self.limits = CreditLimitGenerator(self.reference)
        self.feedback = FeedbackGenerator(self.reference)
        self._lock = threading.Lock()

    def process(self, form) -> Dict:
        controller = ApplicationController(self.forest, self.limits, self.feedback)
        with self._lock:
            return controller.processSubmission(form)


def create_app(service: Optional[CreditFlowService] = None) -> Flask:
    here = Path(__file__).resolve().parent
    app = Flask(__name__, template_folder=str(here / "templates"),
                static_folder=str(here / "static"))
    app.secret_key = os.environ.get("CREDITFLOW_SECRET", secrets.token_hex(16))

    state = {"service": service}

    def get_service() -> CreditFlowService:
        if state["service"] is None:
            state["service"] = CreditFlowService()
        return state["service"]

    gui = ApplicationGUI()
    app.jinja_env.filters["money"] = gui.formatCurrency
    app.jinja_env.filters["money0"] = lambda v: gui.formatCurrency(v, 0)
    app.jinja_env.filters["pct"] = gui.formatPercentage
    app.jinja_env.filters["score"] = gui.formatCreditScore
    app.jinja_env.globals["fmt"] = gui.formatValue
    app.jinja_env.globals["labels"] = config.FEATURE_LABELS
    app.jinja_env.globals["categories"] = config.CATEGORICAL_FEATURES

    def clean_form(source) -> Dict[str, str]:
        return {f: (source.get(f) or "").strip() for f in FORM_FIELDS}

    @app.get("/")
    def index():
        sample = request.args.get("sample")
        values = SAMPLES.get(sample) or session.get("last_form") or {}
        return render_template("index.html", values=values, errors={}, banner=None,
                               active="check")

    @app.post("/check")
    def check():
        form = clean_form(request.form)
        result = get_service().process(form)
        if result["status"] == "error":
            banner = gui.Error(REFILL_FORM, result["errors"])
            return render_template("index.html", values=form, errors=banner["fields"],
                                   banner=banner["banner"], active="check"), 400
        session["last_form"] = form
        return render_template("result.html", r=result, values=form, active="check")

    @app.get("/reset")
    def reset():
        session.pop("last_form", None)
        return redirect(url_for("index"))

    @app.get("/model")
    def model_page():
        forest = get_service().forest
        return render_template("model.html", v=forest.validation, meta=forest.metadata,
                               medians=forest.medians, features=forest.features,
                               n_trees=len(forest.trees), cfg=config, active="model")

    @app.post("/api/predict")
    def api_predict():
        payload = request.get_json(silent=True) or {}
        result = get_service().process(payload)
        status = 400 if result["status"] == "error" else 200
        return jsonify(result), status

    @app.get("/health")
    def health():
        svc = get_service()
        return jsonify({"status": "ok", "trees": len(svc.forest.trees),
                        "reference_status": svc.reference.status})

    return app
