# CreditFlow – Credit Card Application Acceptance Predictor

**Team:** Adarsh Patel · Belikto Lamazhapov · Biraj Guragai

CreditFlow predicts whether a credit card application will be **Approved** or **Denied**
using a **Random Forest built from scratch in Java** (no ML libraries). Approved applicants
get an estimated credit limit and advice on raising it. Denied applicants are compared with
the most similar approved applicant and get rule-based improvement recommendations.
Everything runs in a polished Java Swing desktop app.

## Quick start (from source)

Requires a JDK 11 or newer (`javac -version` to check).

```bash
git clone -b java-implementation https://github.com/V01N05/CreditFlow.git
cd CreditFlow
./run.sh        # Windows: run.bat   - compiles and opens the app
./test.sh       # Windows: test.bat  - compiles and runs the 56 JUnit tests
```

* Classifier: `code/creditflow/model/`
* Unit tests: `tests/`

## Use the app (nothing to install)

1. Open the repository's **Releases** page and download the zip for your computer:
   `CreditFlow-windows.zip`, `CreditFlow-mac.zip` (Apple Silicon) or `CreditFlow-linux.zip`.
2. Unzip it and open the app. Java is built in.
   * **Windows:** open the `CreditFlow` folder and double-click `CreditFlow.exe`.
     If SmartScreen appears, click **More info → Run anyway**.
   * **macOS:** right-click `CreditFlow.app` → **Open** → **Open** (only needed the first
     time, because the app is not signed by Apple).
   * **Linux:** run `CreditFlow/bin/CreditFlow`.

   Extract the zip first. Running the app from inside the zip does not work.
3. Click **Strong profile** or **Risky profile** to fill in an example, then
   **Check my eligibility**.

**If the app does not open (Windows):** double-click `CreditFlow-console.exe` in the same
folder instead. It opens a console window that shows any error message. Errors are also saved
to `CreditFlow-error.log` in your user folder (for example `C:\Users\<you>\`).

**If the window is blank (Linux):** the app automatically restarts itself once with Java's
display fixes for containers and tiling window managers. If it is still blank, try
`./run.sh` from a terminal (not an IDE), or start it with
`NO_AWT_MITSHM=1 _JAVA_AWT_WM_NONREPARENTING=1 ./run.sh`. When debugging in an IDE, set
`CREDITFLOW_NO_RELAUNCH=1` so the debugger stays attached to the app.

## Run from source (developers)

You need a **JDK 11 or newer** (17 recommended, free from https://adoptium.net).
Check with `java -version`. There is nothing else to install.

```bash
git clone -b java-implementation https://github.com/V01N05/CreditFlow.git
cd CreditFlow
```

Run these from the project folder (the one that contains `run.sh`):

| | macOS / Linux | Windows |
|---|---|---|
| Open the desktop app | `./run.sh` | `run.bat` |
| Run all tests | `./test.sh` | `test.bat` |
| Retrain the model (~6 s) | `./run.sh --train` | `run.bat --train` |
| Show model accuracy | `./run.sh --evaluate` | `run.bat --evaluate` |
| Build shareable app in `dist/` | `./package.sh` | (use the GitHub workflow) |

The first run compiles the code into `build/` automatically.

Without the scripts:

```bash
mkdir -p build/classes
javac -d build/classes $(find code -name "*.java")
java -cp build/classes creditflow.Main
```

### Making the downloads

`.github/workflows/package.yml` runs the tests and builds the Windows, macOS and Linux apps on
GitHub's servers. To publish them on the Releases page, create a version tag:

```bash
git tag v1.0
git push origin v1.0
```

Once this workflow is on the `main` branch, you can also start it by hand from the **Actions**
tab (**Build downloads → Run workflow**). The zips then appear under that run's **Artifacts**.

## Project layout

| What | Directory |
|---|---|
| Classifier (Decision Tree + Random Forest) | [`code/creditflow/model/`](code/creditflow/model) |
| All source code | [`code/`](code) |
| Unit and system tests (JUnit 5) | [`tests/`](tests) |
| JUnit 5 libraries | `lib/` |
| Dataset | `data/Credit_Card_Only_2025.csv` |
| Trained model | `models/creditflow_model.txt.gz` |

## The 13 questions the app asks

Age · Occupation · Years employed · Annual income · Credit score · Credit history (years) ·
Savings & assets · Current debt · Defaults on file · Delinquencies (last 2 years) ·
Derogatory marks · Loan intent · **Credit amount requested**

From these the app calculates the debt-to-income, payment-to-income and credit-to-income ratios,
so the model sees 16 features in total.

The **How it works** tab in the app shows the model's accuracy, confusion matrix and
configuration.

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

## Third-party software and credits

The classifier, the application logic and the user interface are our own code; they use only
the Java standard library. The following third-party software is used for testing and for
building the downloadable apps:

| Component | Used for | License |
|---|---|---|
| [JUnit 5](https://junit.org/junit5/) (Jupiter API, Engine and Params 5.5.2; Platform Commons, Engine and Launcher 1.5.2) | Unit and system tests (`lib/`) | [Eclipse Public License 2.0](https://www.eclipse.org/legal/epl-2.0/) |
| [OpenTest4J](https://github.com/ota4j-team/opentest4j) 1.2.0 | Assertion errors used by JUnit (`lib/`) | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| [API Guardian](https://github.com/apiguardian-team/apiguardian) 1.1.0 | Annotations used by JUnit (`lib/`) | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| [Eclipse Temurin](https://adoptium.net) OpenJDK 17 | Java runtime bundled in the Release downloads | [GPL v2 with Classpath Exception](https://openjdk.org/legal/gplv2+ce.html) |
| [GitHub Actions](https://github.com/features/actions): `actions/checkout`, `actions/setup-java`, `actions/upload-artifact`, `actions/download-artifact`, `softprops/action-gh-release` | Automated tests and release builds | MIT |

Dataset: `data/Credit_Card_Only_2025.csv` (22,455 credit card applications).

