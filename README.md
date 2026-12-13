# CreditFlow — Credit Card Application Acceptance Predictor

**Authors:** Adarsh Patel, Belikto Lamazhapov, Biraj Guragai

CreditFlow is a pre-qualification tool. An applicant fills in a short form and gets:

- a prediction (**Approved** / **Denied**) from a Random Forest of 100 decision trees built from scratch (SR-FR-0, SR-FR-1),
- if approved: an estimated **credit limit** and tips for raising it (SR-FR-2),
- if denied: a comparison with the **most similar approved applicant** and personalized **improvement recommendations** (SR-FR-3).

## Where to find things (for grading)

| What | Location |
|---|---|
| **Classifier (Random Forest, decision tree, nodes)** | [`code/creditflow/model/`](code/creditflow/model/) |
| **Unit and system test cases** | [`tests/`](tests/) |
| Unit tests: Test Cases 2.0 – 2.13 | [`tests/test_unit.py`](tests/test_unit.py) |
| System tests 3.1 – 3.9, NFR-01, NFR-02, web tests | [`tests/test_system.py`](tests/test_system.py) |
| Full application source | [`code/`](code/) |
| Dataset | [`data/Credit_Card_Only_2025.csv`](data/Credit_Card_Only_2025.csv) |
| Trained model (100 trees, gzip JSON) | [`models/creditflow_model.json.gz`](models/creditflow_model.json.gz) |

## Quick start

Requires Python 3.10+.

```bash
python -m venv .venv
source .venv/bin/activate          # Windows: .venv\Scripts\activate
pip install -r requirements.txt
```

Run the web app (opens on http://127.0.0.1:5000):

```bash
python code/app.py
```

Run all tests:

```bash
python -m pytest
```

Retrain the model (about 15 seconds):

```bash
python code/train.py
```

## Architecture (layered, per the System Modeling document)

```
code/
├── app.py                      # starts the web server
├── train.py                    # offline training (SR-FR-0)
└── creditflow/
    ├── config.py               # features, hyper-parameters, scales
    ├── data_layer/             # Database layer
    │   ├── dataset.py          #   DataSet, DataTable (load, filter, split, impute)
    │   └── reference.py        #   approved-applicant reference data for comparisons
    ├── model/                  # Classifier
    │   ├── nodes.py            #   DecisionNode, InternalNode, LeafNode
    │   ├── decision_tree.py    #   DecisionTree: createTree(), decisionMaker(), Gini
    │   ├── random_forest.py    #   RandomForest: bootstrap, voting, validation, save/load
    │   └── training.py         #   SR-FR-0 pipeline
    ├── logic/                  # Business logic layer
    │   ├── user_data.py        #   UserData: validation, derived ratios
    │   ├── controller.py       #   ApplicationController: SR-FR-1 routing
    │   ├── credit_limit.py     #   CreditLimitGenerator: SR-FR-2
    │   └── feedback.py         #   FeedbackGenerator: SR-FR-3
    └── ui/                     # User interface layer
        ├── gui.py              #   ApplicationGUI: formatting, error display
        ├── web.py              #   Flask routes
        ├── templates/  static/
```

The UI only calls the `ApplicationController`. It never reads the dataset or the model file directly. Class and method names follow the structural model (for example `DataSet.readFile`, `DecisionTree.decisionMaker`, `RandomForest.countClassifications`, `CreditLimitGenerator.genCreditLimit`, `FeedbackGenerator.selectNearestNeighbor`), so each test maps back to the Testing document.

## Classifier details

Implemented from scratch with NumPy (no scikit-learn), following SR-FR-0:

| Parameter | Value |
|---|---|
| Trees | 100, each on a bootstrap sample of N records drawn with replacement |
| Split | Gini impurity, midpoint thresholds between consecutive unique values |
| Features tried per node | ⌊√17⌋ = 4, re-drawn at every node |
| Max depth / min split / min per child | 20 / 4 / 2 |
| Ties | Leaf tie → Denied (0); 50/50 vote → Denied (0); equal Gini → earlier feature, then lower threshold |
| Data split | Stratified 80/20, seed 42 → 17,964 train / 4,491 test |
| Missing values | Median of **approved** training records (mode for categorical fields) |

### Validation results (4,491 held-out records)

| Accuracy | Precision | Recall | F1 |
|---|---|---|---|
| **92.16%** | 93.99% | 93.17% | 93.58% |

Confusion matrix: TP 2,566 · TN 1,573 · FP 164 · FN 188. NFR-01 (≥ 90%) passes.

## Implementation notes and decisions

- **17 features, not 10.** The Requirements document lists 10 features (m = 3). The Testing document (Section 1.2) keeps all 17 attributes (m = 4). We followed the Testing document. With only the 10 features the forest reached 89.4%, below the NFR-01 target. With 17 it reaches 92.2%. The 10 core features come first in the feature order, so the tie-break rule is unchanged. Categorical fields (`occupation_status`, `loan_intent`) are encoded as ordinal codes from a fixed category list.
- **Derived ratios.** In the dataset, `payment_to_income_ratio` is exactly *(requested amount ÷ 3) ÷ income*. The form asks for the requested amount and computes debt-to-income, credit-to-income and payment-to-income automatically.
- **Interest rate is optional.** Applicants rarely know it. If left blank, the stored training value is used. Without interest rate the accuracy is unchanged (92.2%).
- **Test Case 3.7.** The Testing document expects $22,500. The SR-FR-2 formula gives 0.20 × 100,000 × 0.95 + 0.05 × 50,000 = **$21,500**, and the test asserts the formula's value.
- **SR-FR-2 feedback.** Attributes that lower the limit are flagged with fixed thresholds: credit score below 740, debt-to-income above 20%, payment-to-income above 30%, any default, delinquency or derogatory mark, credit history under 5 years, or savings under 5% of income. The most similar approved applicant with a higher limit is shown for comparison.
- **Privacy.** The denial comparison shows the neighbor's financial values but not their `customer_id`.

## API

`POST /api/predict` takes the form fields as JSON and returns the prediction, votes, and the credit limit or denial report. A request with invalid input gets status 400 with `"message": "refill form"`.
