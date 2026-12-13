# CreditFlow — 12-feature rebuild

Educational Java 17 credit-card eligibility predictor based on the CreditFlow requirements, system modeling and testing documents, revised to use the twelve requested CSV inputs. Not validated for actual lending or underwriting.

## Build and run

From the extracted CreditFlow directory, using JDK 17 or newer:

```powershell
javac --release 17 -d out src/*.java
java -cp out Main
```

The included `creditflow.model` was retrained for the new input schema. No training is needed to launch the application. To explicitly retrain or evaluate:

```powershell
java -Xmx1g -cp out Main --train
java -cp out Main --evaluate
java -Xmx1g -cp out Tests
```

To train on the original full dataset instead of the bundled credit-card-only dataset, supply its path after `--train`. To evaluate every eligible feature at every node, append `--all-features` after the CSV path. The bundled model uses the documented random-subset mode.

If you prefer a flat source layout, move all files from `src` into the main project directory (keep `data` and `creditflow.model` in place), then use `javac *.java` and `java Main`. For a group repository, copy the updated files into your existing clone; do not initialize an unrelated repository.

## Revised input/output contract

Exactly twelve eligible predictive attributes:

| Attribute | Type |
|---|---|
| age | Integer |
| occupation_status | Categorical |
| years_employed | Numeric |
| annual_income | Numeric |
| credit_score | Integer |
| credit_history_years | Numeric |
| savings_assets | Numeric |
| current_debt | Numeric |
| defaults_on_file | Binary |
| delinquencies_last_2yrs | Integer |
| derogatory_marks | Integer |
| loan_intent | Categorical |

The actual CSV spellings are `savings_assets` and `defaults_on_file`.

`loan_status` remains the sole supervised classification target (1 approved, 0 denied). `customer_id` is metadata for reference tie-breaking; `product_type` is filtering metadata. `loan_amount`, `interest_rate`, `debt_to_income_ratio`, `loan_to_income_ratio`, and `payment_to_income_ratio` are excluded from model inputs and are not separately predicted. This interprets the requested remaining “target features” as non-input/outcome-side fields; multi-output prediction would require a separate specification. DTI is calculated from debt/income for credit-limit calculation and feedback only; it cannot be used in any tree split. PTI is no longer collected or used in feedback.

## Training

1. Read CSV, retain valid Credit Card rows, stratify 80/20 with seed 42.
2. Compute numeric medians and categorical modes from approved training records only; apply to missing/invalid feature values in training and testing. Mode ties use lexicographic order. Unknown categorical training values are treated as missing; unknown user inputs are rejected.
3. After preprocessing, construct 100 independent bootstrap samples of training-set size, with replacement, one per tree. Never bootstrap holdout records.
4. Each decision node randomly samples floor(sqrt(12)) = 3 candidate fields by default. Gini impurity chooses the best split dynamically. Numeric features evaluate all distinct adjacent midpoints; categorical features evaluate every unique binary partition of the category set, with no ordinal ranking. Categorical nodes store a membership bitmask in the existing split-threshold field. Fixed category order is part of the model schema; changing it requires retraining. Ties use CSV feature order and first/lower threshold or mask. Maximum depth 20, minimum split size 4, minimum child size 2. No impurity reduction means a leaf. Majority ties return Denied.
5. Validate against the untouched test subset and persist the model, preprocessing statistics, approved reference profiles and metrics. The old 10-feature serialized model is intentionally incompatible.

## Feedback

The documented SR-FR-2 credit-limit formula is retained. Approved applicants are compared with the nearest approved training profile with a higher computed limit. Denied applicants are compared with the nearest approved training profile. Distance now uses all twelve selected attributes, capped normalized numeric differences and 0/1 categorical mismatch; the new numeric scales are 20 years for age and 10 years for employment. Existing scales remain for the other eight numeric features. Equal distances use customer ID tie-breaking. The denial comparison shows credit score, annual income, debt and derived DTI. Six remaining denial rules retain their original order; PTI rule removed because the applicant no longer provides it. Neither path reruns the classifier. Reference rows are from training only.

## Source layout

- `Main`, `ApplicationGUI`, `UserData`, `ApplicationController`: startup, form and submission routing.
- `DataSet`, `DataTable`: CSV, data filtering, stratification, imputation, bootstrap utility and storage.
- `RandomForest`, `DecisionTree`, `DecisionNode`, `InternalNode`, `LeafNode`: independent tree training and classification.
- `CreditLimitGenerator`, `FeedbackGenerator`: formula and recommendations.
- `Tests`: standalone dependency-free regression suite.

## Verified results

See `training.log`, `results.txt`, `tests.txt` and `sample-results.txt`. The bundled 100-tree model has 17,964 training and 4,491 testing records. TP=2484, TN=1453, FP=284, FN=270. Accuracy 87.66%, precision 89.74%, recall 90.20%, F1 89.97%. All 38 regression tests passed. Headless timing over 100 submissions: 58 approved and 42 denied, maximum 21.683 ms. The actual holdout does not meet the original 90% target. GUI rendering latency, interactive GUI testing and participant usability acceptance testing are not verified. No tuning against the holdout was performed. The dataset and serialized reference records are visible to local filesystem users; this is not a production security boundary. Load only trusted model files. Use of age in real lending would require legal and fairness review; the project is an educational demonstration.

## Manual GUI examples (backend verified)

| Input | Approved example | Denied example |
|---|---|---|
| age | 40 | 32 |
| occupation_status | Employed | Employed |
| years_employed | 17.2 | 13.4 |
| annual_income | 25579 | 32015 |
| credit_score | 692 | 570 |
| credit_history_years | 5.3 | 7.3 |
| savings_assets | 895 | 253 |
| current_debt | 10820 | 1120 |
| defaults_on_file | 0 | 0 |
| delinquencies_last_2yrs | 0 | 0 |
| derogatory_marks | 0 | 2 |
| loan_intent | Business | Personal |

Expected with bundled model: first Approved with $2,100 limit; second Denied with comparison and credit-score, derogatory-mark and savings recommendations. These are historical sample rows, not independent holdout performance evidence. For invalid input, use credit score -50 or omit the occupation selection. No prediction should be produced.
