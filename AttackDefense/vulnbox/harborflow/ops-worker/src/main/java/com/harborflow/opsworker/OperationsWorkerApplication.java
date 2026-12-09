package com.harborflow.opsworker;

import org.eclipse.jetty.client.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.Request;
import org.eclipse.jetty.client.transport.HttpClientTransportDynamic;
import org.eclipse.jetty.http.HttpMethod;
import org.eclipse.jetty.http.HttpVersion;
import org.eclipse.jetty.http2.client.HTTP2Client;
import org.eclipse.jetty.http2.client.transport.ClientConnectionFactoryOverHTTP2;
import org.eclipse.jetty.io.ClientConnector;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OperationsWorkerApplication {
    private static final Pattern STRING_FIELD_PATTERN_TEMPLATE = Pattern.compile("\"FIELD\"\\s*:\\s*\"([^\"]*)\"");

    private final URI baseUri;
    private final long delaySeconds;
    private final long statsEvery;
    private final Duration requestTimeout;

    private OperationsWorkerApplication(URI baseUri, long delaySeconds, long statsEvery, Duration requestTimeout) {
        this.baseUri = baseUri;
        this.delaySeconds = delaySeconds;
        this.statsEvery = statsEvery;
        this.requestTimeout = requestTimeout;
    }

    public static void main(String[] args) throws Exception {
        URI baseUri = URI.create(System.getenv().getOrDefault("HARBORFLOW_INTERNAL_BASE_URL", "http://app:8080"));
        long delaySeconds = Long.parseLong(System.getenv().getOrDefault("HARBORFLOW_OPS_WORKER_DELAY_SECONDS", "2"));
        long statsEvery = Long.parseLong(System.getenv().getOrDefault("HARBORFLOW_OPS_WORKER_STATS_EVERY", "30"));
        Duration requestTimeout = Duration.ofSeconds(Long.parseLong(System.getenv().getOrDefault("HARBORFLOW_OPS_WORKER_REQUEST_TIMEOUT_SECONDS", "30")));

        OperationsWorkerApplication application = new OperationsWorkerApplication(baseUri, delaySeconds, statsEvery, requestTimeout);
        application.run();
    }

    private void run() throws Exception {
        System.out.println("HarborFlow ops-worker starting against " + baseUri);

        ClientConnector connector = new ClientConnector();
        HTTP2Client http2Client = new HTTP2Client(connector);
        HttpClientTransportDynamic transport = new HttpClientTransportDynamic(connector, new ClientConnectionFactoryOverHTTP2.HTTP2(http2Client));
        HttpClient client = new HttpClient(transport);
        client.setMaxConnectionsPerDestination(1);
        client.setMaxRequestsQueuedPerDestination(256);
        client.setIdleTimeout(requestTimeout.toMillis());
        client.start();

        try {
            waitForHealth(client);

            long iteration = 0;
            while (true) {
                if (iteration % statsEvery == 0) {
                    executeCycle(client, List.of(
                            request(HttpMethod.GET, "/actuator/health"),
                            request(HttpMethod.POST, "/internal/jobs/process-next"),
                            request(HttpMethod.GET, "/internal/jobs/stats"),
                            request(HttpMethod.GET, "/internal/cache/stats"),
                            request(HttpMethod.GET, "/internal/reports/summary")
                    ));

                    String discovery = executeRequest(client, request(HttpMethod.GET, "/internal/runtime/discovery"));
                    String latestDocumentId = extractStringField(discovery, "latestDocumentId");
                    String latestOrganizationId = extractStringField(discovery, "latestOrganizationId");

                    if (!latestDocumentId.isBlank()) {
                        executeRequest(client, request(HttpMethod.GET, "/internal/runtime/documents/" + latestDocumentId));
                    }
                    if (!latestOrganizationId.isBlank()) {
                        executeRequest(client, request(HttpMethod.GET, "/internal/runtime/orgs/" + latestOrganizationId));
                    }
                } else {
                    executeCycle(client, List.of(
                            request(HttpMethod.GET, "/actuator/health"),
                            request(HttpMethod.POST, "/internal/jobs/process-next")
                    ));
                }

                iteration++;
                TimeUnit.SECONDS.sleep(delaySeconds);
            }
        } finally {
            client.stop();
        }
    }

    private void waitForHealth(HttpClient client) throws Exception {
        while (true) {
            try {
                ContentResponse response = send(client, request(HttpMethod.GET, "/actuator/health"));
                if (response.getStatus() < 500) {
                    return;
                }
            } catch (Exception ignored) {
                System.out.println("ops-worker waiting for HarborFlow app");
                TimeUnit.SECONDS.sleep(2);
                continue;
            }

            System.out.println("ops-worker waiting for HarborFlow app");
            TimeUnit.SECONDS.sleep(2);
        }
    }

    private void executeCycle(HttpClient client, List<RequestPlan> requests) {
        for (RequestPlan requestPlan : requests) {
            try {
                executeRequest(client, requestPlan);
            } catch (Exception ex) {
                System.out.println("{\"path\":\"" + requestPlan.path + "\",\"error\":\"" + sanitize(ex.getMessage()) + "\"}");
            }
        }
    }

    private String executeRequest(HttpClient client, RequestPlan requestPlan) throws Exception {
        ContentResponse response = send(client, requestPlan);
        String content = response.getContentAsString();
        System.out.println(content);
        return content;
    }

    private ContentResponse send(HttpClient client, RequestPlan requestPlan) throws Exception {
        Request request = client.newRequest(baseUri.resolve(requestPlan.path))
                .version(HttpVersion.HTTP_2)
                .timeout(requestTimeout.toMillis(), TimeUnit.MILLISECONDS)
                .method(requestPlan.method.asString());
        request.headers(headers -> headers.put("X-Worker-Transport", "runtime-http"));
        return request.send();
    }

    private RequestPlan request(HttpMethod method, String path) {
        return new RequestPlan(method, path);
    }

    private String sanitize(String message) {
        if (message == null || message.isBlank()) {
            return "request_failed";
        }
        return message.replace("\"", "'");
    }

    private String extractStringField(String json, String field) {
        Pattern fieldPattern = Pattern.compile(STRING_FIELD_PATTERN_TEMPLATE.pattern().replace("FIELD", Pattern.quote(field)));
        Matcher matcher = fieldPattern.matcher(json);
        return matcher.find() ? matcher.group(1) : "";
    }

    private record RequestPlan(HttpMethod method, String path) {
    }
}
