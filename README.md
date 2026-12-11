# CreditFlow — Credit Card Application Acceptance Predictor

Java 17+ | Swing | Random Forest implemented from scratch | Educational demonstration only

## Run

Open a terminal at the extracted CreditFlow folder. A trained model and the actual validation report are included.

```sh
javac --release 17 -d out src/*.java
java -cp out Main
```

Offline retraining (not needed for normal GUI use):

```sh
java -Xmx768m -cp out Main --train
```

To compare every eligible attribute at every decision node instead of a random candidate subset:

```sh
java -Xmx768m -cp out Main --train data/Credit_Card_Only_2025.csv --all-features
```

This overwrites the saved model and results after successful training. The packaged model uses the documented random-subset mode. The all-feature mode is implemented and exercised on a synthetic split test but has not been trained and evaluated on the complete dataset. It is less random in its feature selection than the default mode.

```sh
java -cp out Main --evaluate
java -cp out Tests
```

The CSV parser supports the supplied simple, unquoted CSV format; it is not a general quoted-field CSV parser. Load only locally generated, trusted model files (Java serialization).

## Specification mapping

- Requirements PDF pp. 4–20: SR-FR-0, 100 trees, seed 42, stratified 80/20 holdout, approved-only medians, depth 20, minimum parent size 4, minimum child size 2, Gini, ties denied, validation, persistence.
- Requirements PDF pp. 20–22: SR-FR-1, validated input, derived ratios and one forest prediction per submission.
- Requirements PDF pp. 23–26: SR-FR-2, actual credit-limit formula and comparison with a higher-limit approved profile.
- Requirements PDF pp. 27–32: SR-FR-3, ten normalized differences, lexicographic tie-breaking, five displayed comparisons, seven independent ordered recommendation rules, exception messages and disclaimer.
- System Modeling PDF pp. 2–7: UI, business logic and data layers; controller routing; abstract DecisionNode with InternalNode and LeafNode implementations. Main is an additional startup entry point. ImputationErrorException and Tests are additional support classes.
- Testing PDF pp. 5–17: regression checks and measurable acceptance targets.

## Training pipeline

1. Read and filter credit card rows, remove invalid target labels.
2. Stratify training and testing sets without replacement.
3. Compute financial-feature medians using approved training cases only. Impute both partitions with the same medians. Abort if a required median is unavailable.
4. Finish preprocessing. The reserved test set is isolated from model construction.
5. Post-preprocessing training: for each of 100 trees, draw a fresh N-row bootstrap with replacement from the training set, then recursively construct the tree.
6. At each node, discover eligible columns from the table schema and input contract. By default randomly choose floor(sqrt(F)) candidates without replacement at that node (3 for F=10). In all-feature mode use all eligible columns. No attribute or threshold is assigned to a particular node in advance. Sort numeric values, evaluate all distinct midpoints via running class counts, and select the greatest positive Gini reduction. Tie order is CSV column order, then lowest threshold.
7. Validate the finished model on the untouched holdout, save model and metrics. Normal application startup loads the saved model; it never trains.

The ten eligible financial fields are deliberately retained as an input contract, per SR-FR-0 p.5. This is not unrestricted feature discovery across all 20 CSV columns. Identifiers, labels, product type and non-form columns never become splitting attributes. Metadata remains in the loaded row objects; the GUI does not expose it directly. The desktop bundle is not a security boundary: users with filesystem access can inspect its dataset/model. Production deployment would require server-side storage and access control, privacy review, fairness assessment, and validated underwriting policy.

## Source classes

| Class | Responsibility |
|---|---|
| Main | Offline training / online startup |
| DataSet | CSV read, model persistence |
| DataTable | Filtering, stratification, medians, bootstrap utility |
| DecisionNode | Abstract node contract |
| InternalNode | Threshold routing and partitioning |
| LeafNode | Classification and majority tie rule |
| DecisionTree | Recursive tree generation and Gini split search |
| RandomForest | Training orchestration, bootstraps, votes, metrics |
| UserData | Form validation and derived ratios |
| ApplicationController | One prediction and branch routing |
| CreditLimitGenerator | Formula and clamps |
| FeedbackGenerator | Nearest-neighbor search and recommendation rules |
| ApplicationGUI | Swing form, output and formatting |
| Tests | Regression checks and headless timing |

## Actual results and remaining acceptance work

See results.txt, tests.txt and training.log. The 100-tree default model achieved 88.7108% accuracy, below the 90% requirement. 32 regression checks passed. The 100-submission controller benchmark excludes GUI rendering, so it does not by itself establish full NFR-02 compliance. Interactive GUI verification, actual error-banner rendering, complete system test fixture verification, corrupted-file persistence test and human usability acceptance testing remain pending. No human participation or acceptance results are fabricated.

## Specification conflicts and choices

- Testing PDF p.1 gives both 22,450 and 22,455; actual filtered count is 22,455.
- Testing PDF pp.4–5 describes attribute selection as 5–7 and places bootstrap in preprocessing. Requirements PDF pp.5,9–15 and the latest user instruction take precedence: ten eligible inputs, no predetermined node split, and bootstrapping after preprocessing inside training.
- The phrase “post-processing” is interpreted as after preprocessing but before individual tree construction. Sampling after training would not train a bootstrapped forest.
- The Testing PDF test 3.7 expects $22,500, but the specified formula yields $21,500 (20,000 × 0.95 + 2,500). Formula is authoritative. A high-quality profile is not automatically guaranteed to have no higher-limit neighbor.
- The Testing PDF 2.8 example lists only four fields, but complete application validation needs all nine direct fields. Tests provide the remaining required fields. Required payment uses the dataset's ratio units (payment / annual income) as documented; it is not assumed to be an annualized monthly payment.
- Credit score range 300–850, positive income, nonnegative finite values, binary defaults and integer adverse counts are implementation validation choices. For very low income where the formula cap falls below $500, the $500 floor takes priority. Rounding follows the PDF (clamp then round), which can round slightly above a non-multiple-of-100 income cap.
- Approved-reference comparisons are limited to approved training rows, to keep holdout independent; no applicant ID is rendered. SR-FR-2 flags beneficial changes in the actual limit formula, including income and savings; it does not claim that history length alone affects a formula that does not contain history length. The recommendation rules do not rerun the forest.
- The requirements do not specify whether the stored feature order must match the printed list or the dataset header. CSV order is used for reproducible ties.
- Model and source are AI-assisted. Students must review, understand and verify them before submission. This is not validated lending software; do not use it to make actual credit decisions.
