package kz.bizflow.report.jasper;

import kz.bizflow.common.web.ApiException;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimpleXlsxReportConfiguration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Компиляция шаблонов (с кешированием), заполнение данными и экспорт в PDF/XLSX.
 */
@Component
public class JasperRenderer {

    public static final Locale KZ = Locale.forLanguageTag("ru-KZ");

    public enum Format {
        PDF("application/pdf", "pdf"),
        XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

        public final String contentType;
        public final String extension;

        Format(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }

        public MediaType mediaType() {
            return MediaType.parseMediaType(contentType);
        }

        public static Format parse(String value) {
            return value != null && value.equalsIgnoreCase("xlsx") ? XLSX : PDF;
        }
    }

    private final Map<String, JasperReport> cache = new ConcurrentHashMap<>();

    /** Компиляция пользовательского шаблона; ошибки шаблона возвращаются пользователю понятным сообщением. */
    public JasperReport compile(String jrxml) {
        try {
            return JasperCompileManager.compileReport(new ByteArrayInputStream(jrxml.getBytes(StandardCharsets.UTF_8)));
        } catch (JRException e) {
            throw ApiException.business("TEMPLATE_INVALID", "Шаблон содержит ошибки: " + e.getMessage());
        }
    }

    public JasperReport cached(String key, String jrxml) {
        return cache.computeIfAbsent(key + ":" + jrxml.hashCode(), k -> compile(jrxml));
    }

    public String classpathTemplate(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Шаблон не найден: " + path, e);
        }
    }

    public JasperPrint fill(JasperReport report, Map<String, Object> params, Collection<Map<String, ?>> rows) {
        Map<String, Object> all = new HashMap<>(params);
        all.put(JRParameter.REPORT_LOCALE, KZ);
        try {
            return JasperFillManager.fillReport(report, all, new JRMapCollectionDataSource(rows));
        } catch (JRException e) {
            throw new IllegalStateException("Ошибка формирования отчёта: " + e.getMessage(), e);
        }
    }

    public byte[] export(JasperPrint print, Format format) {
        try {
            if (format == Format.PDF) {
                return JasperExportManager.exportReportToPdf(print);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            JRXlsxExporter exporter = new JRXlsxExporter();
            exporter.setExporterInput(new SimpleExporterInput(print));
            exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out));
            SimpleXlsxReportConfiguration cfg = new SimpleXlsxReportConfiguration();
            cfg.setDetectCellType(true);
            cfg.setRemoveEmptySpaceBetweenRows(true);
            cfg.setRemoveEmptySpaceBetweenColumns(true);
            cfg.setWhitePageBackground(false);
            cfg.setOnePagePerSheet(false);
            exporter.setConfiguration(cfg);
            exporter.exportReport();
            return out.toByteArray();
        } catch (JRException e) {
            throw new IllegalStateException("Ошибка экспорта отчёта: " + e.getMessage(), e);
        }
    }
}
