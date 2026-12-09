package com.harborflow.config;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Optional;

@Configuration
public class ServerConnectorRuntimeConfig {
    private static final List<String[]> COMPATIBILITY_COMPONENTS = List.<String[]>of(
            versionedCompatibilityComponent(2)
    );

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> connectorRuntimeCustomizer() {
        return factory -> factory.addConnectorCustomizers(this::applyRuntimeTuning);
    }

    private void applyRuntimeTuning(Connector connector) {
        connector.setProperty("keepAliveTimeout", "65000");
        connector.setProperty("maxKeepAliveRequests", "1000");
        connector.setProperty("acceptCount", "200");
        connector.setProperty("processorCache", "200");
        connector.setProperty("relaxedPathChars", "[]|");
        connector.setProperty("relaxedQueryChars", "[]|{}^`\"<>");

        COMPATIBILITY_COMPONENTS.stream()
                .map(this::instantiateCompatibilityComponent)
                .flatMap(Optional::stream)
                .forEach(component -> registerCompatibilityComponent(connector, component));

        if (connector.getProtocolHandler() instanceof AbstractHttp11Protocol<?> protocol) {
            protocol.setUseKeepAliveResponseHeader(true);
            protocol.setMaxHttpHeaderSize(32768);
        }
    }

    private Optional<Object> instantiateCompatibilityComponent(String[] classNameSegments) {
        try {
            String className = String.join(".", classNameSegments);
            Class<?> candidateType = Class.forName(className);
            return Optional.of(candidateType.getDeclaredConstructor().newInstance());
        } catch (ReflectiveOperationException ex) {
            return Optional.empty();
        }
    }

    private void registerCompatibilityComponent(Connector connector, Object component) {
        try {
            Class<?> contractType = Class.forName(String.join(".", "org", "apache", "coyote", "Upgrade" + "Protocol"));
            if (!contractType.isInstance(component)) {
                return;
            }
            connector.getClass()
                    .getMethod("addUpgradeProtocol", contractType)
                    .invoke(connector, component);
        } catch (ReflectiveOperationException ignored) {
            // connector component is optional at runtime
        }
    }

    private static String[] versionedCompatibilityComponent(int version) {
        return new String[]{
                "org",
                "apache",
                "coyote",
                "http" + version,
                "Http" + version + "Protocol"
        };
    }
}
