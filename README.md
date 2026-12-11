# Credit Card Approval Prediction System
CSCI 370 educational prototype. Java 17+; no external libraries. Run from this directory.

```sh
javac -d out src/*.java
java -cp out Main
java -cp out Main --evaluate
java -cp out Tests
```
GUI requires a desktop environment. Enter all ten fields; monetary amounts in dollars, ratios as decimals. Click Evaluate application. No applicant data is saved. Results are educational only, not actual underwriting decisions.

## Architecture and traceability
- DataTable: CSV loading, credit-card filtering, approved-only training medians and imputation (SR-FR-0).
- DecisionTree: recursive numeric CART-style splits, weighted Gini reduction, random subset of three features per node (SR-FR-0).
- RandomForest: 51 full-size bootstrap samples with replacement, majority vote, ties denied (SR-FR-0/1).
- Feedback: deterministic illustrative limit and range-normalized Euclidean nearest approved neighbor (SR-FR-2/3). For approval, only neighbors with strictly greater calculated limit qualify. For denial, all approved training records qualify. Only favorable differences are displayed; these are comparisons, not causal explanations or guarantees.
- Main: seeded 80/20 split, training once per process, holdout evaluation, Swing form and validation. No separate controller.

Interaction: Main -> DataTable -> RandomForest -> DecisionTree (training); GUI -> RandomForest -> DecisionTree (prediction); GUI -> Feedback (limit and/or recommendations). Feedback never calls RandomForest.

## Data and choices requiring review
50,000 source records, 22,455 credit card records (13,770 approved, 8,685 denied); 17,964 training and 4,491 testing. Ten numeric features listed in DataTable; target loan_status (0/1). No empty cells in the credit-card subset. Imputation is nevertheless implemented and tested with synthetic records. Seed 42; maximum depth 12; minimum leaf size 5. CSV reader assumes the supplied simple unquoted format.

The exact previously established credit limit formula and final assignment 2/3 submissions were not available. The provisional formula is: capacity = max(0, annual_income / 12 * (1 - min(1, DTI + PTI))); factor = clamp((credit_score - 300)/550, 0, 1); limit = min(50000, floor(max(0, 3*capacity*factor + 0.05*savings_assets)/100)*100). It is not a validated lending formula. DTI and PTI are accepted as supplied; their consistency is not checked. The dataset's payment-to-income ratio may depend on the requested loan and may not be available before a real credit decision; assess leakage and deployment suitability before interpreting accuracy. No fairness or external validation performed.

## Testing and remaining work
See results.txt and tests.txt for actual execution logs. GUI compilation verified; interactive GUI and acceptance tests require a desktop and team review. Formal report, UML diagrams matching the team's final submissions, screenshots, genuine meeting logs, individual contributions, and GitHub publication remain to be completed. No fabricated meeting records. AI generated this implementation and tests; students must review, verify and be able to defend the code under the syllabus policy.
