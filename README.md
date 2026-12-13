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

## Get it

```bash
git clone https://github.com/V01N05/CreditFlow.git
cd CreditFlow
git checkout java-implementation
./run.sh
```

## Run it

```bash
./run.sh                 # open the desktop app   (Windows: run.bat)
./run.sh --train         # retrain the model from the CSV (~6 s)
./run.sh --evaluate      # print the saved model's validation metrics
./test.sh                # compile and run all JUnit tests   (Windows: test.bat)
```

The scripts compile into `build/` on first use. If the model file is missing, the app trains
it automatically on start-up.

### The 13 questions the app asks

Age · Occupation · Years employed · Annual income · Credit score · Credit history (years) ·
Savings & assets · Current debt · Defaults on file · Delinquencies (last 2 years) ·
Derogatory marks · Loan intent · **Credit amount requested**

From these the app calculates the debt-to-income, payment-to-income and credit-to-income ratios,
so the model sees 16 features in total.

In the app, click **Strong profile** or **Risky profile** to fill the form with an example,
then **Check my eligibility**. **How it works** shows the model's accuracy, confusion
matrix and configuration.

## Results

| Metric (4,491 held-out test applications) | Value |
|---|---|
| Accuracy (NFR-01 target ≥ 90%) | **92.07%** (4,135 correct) |
| Precision | 93.86% |
| Recall | 93.17% |
| F1-score | 93.51% |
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
thresholds at midpoints between consecutive unique values · ⌊√16⌋ = 4 random features
chosen again at every node · maximum depth 20 · at least 4 records to split and 2 per child ·
ties at a leaf or in the vote (50 of 100) go to **Denied** · stratified 80/20 split
(17,964 / 4,491) · missing values filled with the median of **approved** training records ·
random seed 42.

## Design decisions and notes

* **Which questions to ask.** We compared feature sets on the same 80/20 split (100 trees):

  | Questions | Accuracy |
  |---|---|
  | 10 core financial features only | 88.7% |
  | The 12 planned questions | 88.2% |
  | 12 questions + debt-to-income (derived) | 90.0% (89.96% with another seed, so not reliable) |
  | **12 questions + credit amount requested** (16 features with derived ratios) | **92.1%** |

  Adding one question, the credit amount requested, is what gets the model reliably above
  90%. It also lets us compute payment-to-income, which the spec lists as a core feature and
  which recommendation rule 3 and Test Cases 3.4 and 3.8 depend on. Interest rate is not
  used, because the applicant is never asked for it.
* **Payment-to-income ratio.** In the dataset this equals (loan amount ÷ 3) ÷ annual income,
  so the app derives the yearly payment the same way when the applicant does not enter one.
* **Test Case 3.7.** The Testing document expects a limit of $22,500. Applying the SR-FR-2
  formula gives 0.20 × 100,000 × 1.0 × 0.95 × 1.0 + 0.05 × 50,000 = **$21,500**, so the
  test checks for $21,500.
* **Test doubles.** Test Case 2.9 uses small hand-written subclasses instead of a mocking
  library, so the project has no dependencies beyond JUnit.
