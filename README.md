# CreditFlow – Credit Card Application Acceptance Predictor

**Team:** Adarsh Patel · Belikto Lamazhapov · Biraj Guragai

CreditFlow predicts whether a credit card application will be **Approved** or **Denied**
using a **Random Forest built from scratch in Java** (no ML libraries). Approved applicants
get an estimated credit limit and advice on raising it. Denied applicants are compared with
the most similar approved applicant and get rule-based improvement recommendations.
Everything runs in a polished Java Swing desktop app.

## Where to find things (for grading)

| What | Directory |
|---|---|
| **Classifier** (Decision Tree + Random Forest) | [`code/creditflow/model/`](code/creditflow/model) |
| All implementation code | [`code/`](code) |
| **Unit and system test cases** (JUnit 5) | [`tests/`](tests) |
| Dataset | `data/Credit_Card_Only_2025.csv` |
| Trained model | `models/creditflow_model.txt.gz` |

## Requirements

* **JDK 11 or newer** (developed with JDK 17). There are no other dependencies.
  The JUnit 5 jars needed by the tests are included in `lib/`.

## Run it

```bash
./run.sh                 # open the desktop app   (Windows: run.bat)
./run.sh --train         # retrain the model from the CSV (~6 s)
./run.sh --evaluate      # print the saved model's validation metrics
./test.sh                # compile and run all JUnit tests   (Windows: test.bat)
```

The scripts compile into `build/` on first use. If the model file is missing, the app trains
it automatically on start-up.

In the app, click **Strong profile** or **Risky profile** to fill the form with an example,
then **Check my eligibility**. **How it works** shows the model's accuracy, confusion
matrix and configuration.

## Results

| Metric (4,491 held-out test applications) | Value |
|---|---|
| Accuracy (NFR-01 target ≥ 90%) | **91.85%** (4,125 correct) |
| Precision | 93.77% |
| Recall | 92.88% |
| F1-score | 93.32% |
| Response time (NFR-02 target ≤ 30 s) | about 10 ms per submission |

## Architecture

```
code/creditflow/
├── Config.java                 constants: features, hyper-parameters, paths
├── Main.java                   entry point (GUI / --train / --evaluate)
├── data/                       DataSet, DataTable, ReferenceData, Neighbor, ImputationErrorException
├── model/                      ← the classifier
│   ├── DecisionNode.java       abstract node (+ serialisation)
│   ├── InternalNode.java       attribute <= threshold → left, else right
│   ├── LeafNode.java           Approved (1) / Denied (0); ties → Denied
│   ├── DecisionTree.java       Gini impurity, decisionMaker, createTree
│   ├── RandomForest.java       bootstrap training, majority vote, validation, save/load
│   ├── Metrics.java            accuracy, precision, recall, F1, confusion matrix
│   └── ModelTrainer.java       full SR-FR-0 pipeline
├── logic/                      UserData (SR-FR-1), CreditLimitGenerator (SR-FR-2),
│                               FeedbackGenerator (SR-FR-3), ApplicationController
└── ui/                         ApplicationGUI (formatting + error state) and the Swing screens
tests/creditflow/
├── DataLayerTest.java          Test Cases 2.0 – 2.3
├── ModelTest.java              Test Cases 2.4 – 2.7
├── LogicTest.java              Test Cases 2.8 – 2.11
├── GuiTest.java                Test Cases 2.12 – 2.13
├── SystemTest.java             Test Cases 3.1 – 3.9, NFR-01, NFR-02
├── TestSupport.java            shared fixtures (real records CUST100000 / CUST100005)
└── RunAllTests.java            console test runner (JUnit Platform Launcher)
```

### Random Forest settings (SR-FR-0)

100 trees · bootstrap sample of N records with replacement per tree · Gini impurity ·
thresholds at midpoints between consecutive unique values · ⌊√17⌋ = 4 random features
chosen again at every node · maximum depth 20 · at least 4 records to split and 2 per child ·
ties at a leaf or in the vote (50 of 100) go to **Denied** · stratified 80/20 split
(17,964 / 4,491) · missing values filled with the median of **approved** training records ·
random seed 42.

## Design decisions and notes

* **17 features.** The Requirements document lists 10 core features and the Testing document
  (§1.2) lists 17. We use all 17 (m = 4): with 10 features accuracy was about 89.4%, which is
  below the NFR-01 target, and with 17 it is 91.9%.
* **Payment-to-income ratio.** In the dataset this equals (loan amount ÷ 3) ÷ annual income,
  so the app derives the yearly payment the same way when the applicant does not enter one.
* **Interest rate is optional.** If it is left blank, the stored training median is used.
* **Test Case 3.7.** The Testing document expects a limit of $22,500. Applying the SR-FR-2
  formula gives 0.20 × 100,000 × 1.0 × 0.95 × 1.0 + 0.05 × 50,000 = **$21,500**, so the
  test checks for $21,500.
* **Test doubles.** Test Case 2.9 uses small hand-written subclasses instead of a mocking
  library, so the project has no dependencies beyond JUnit.
