package rpost;

import io.github.rpost.temporal.devserver.TemporalDevServer;
import io.temporal.api.workflowservice.v1.ListNamespacesRequest;
import io.temporal.api.workflowservice.v1.ListNamespacesResponse;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class TemporalDevServerTest {

    @Test
    public void shouldConnectFromClient() {
        try (TemporalDevServer temporalDevServer = TemporalDevServer.startWithDefaultPort()) {
            TestWorkflowEnvironment testWorkflowEnvironment = TestWorkflowEnvironment.newInstance(
                    TestEnvironmentOptions.newBuilder()
                            .setUseExternalService(true)
                            .build()
            );

            WorkflowServiceStubs wss = testWorkflowEnvironment.getWorkflowServiceStubs();

            ListNamespacesResponse listNamespacesResponse = wss.blockingStub().listNamespaces(
                    ListNamespacesRequest.newBuilder()
                            .build()
            );

            Assertions.assertNotNull(listNamespacesResponse);
        }
    }
}
