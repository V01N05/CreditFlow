package creditflow;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

import java.io.PrintWriter;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;
import static org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request;

/** Runs every JUnit 5 test in the creditflow package and prints a readable report. */
public final class RunAllTests {

    private RunAllTests() {
    }

    public static void main(String[] args) {
        LauncherDiscoveryRequest discovery = request().selectors(selectPackage("creditflow")).build();
        Launcher launcher = LauncherFactory.create();
        SummaryGeneratingListener summary = new SummaryGeneratingListener();
        TestExecutionListener printer = new TestExecutionListener() {
            @Override
            public void executionFinished(TestIdentifier id, TestExecutionResult result) {
                if (!id.isTest()) {
                    return;
                }
                String mark = result.getStatus() == TestExecutionResult.Status.SUCCESSFUL ? "  PASS  " : "  FAIL  ";
                System.out.println(mark + id.getDisplayName());
                result.getThrowable().ifPresent(t -> System.out.println("        " + t));
            }
        };
        long start = System.nanoTime();
        launcher.execute(discovery, summary, printer);
        TestExecutionSummary s = summary.getSummary();
        System.out.println();
        System.out.printf("%d tests: %d passed, %d failed (%.1f s)%n", s.getTestsFoundCount(),
                s.getTestsSucceededCount(), s.getTestsFailedCount(), (System.nanoTime() - start) / 1e9);
        if (s.getTestsFailedCount() > 0) {
            s.printFailuresTo(new PrintWriter(System.out));
            System.exit(1);
        }
    }
}
