package com.harborflow.reports.signer;

import com.harborflow.reports.entity.ReportExport;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class ReportSigner {
    public String sign(ReportExport export) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String value = export.getId() + ":" + export.getOrganizationId() + ":" + export.getExportType() + ":" + export.getTargetId();
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
