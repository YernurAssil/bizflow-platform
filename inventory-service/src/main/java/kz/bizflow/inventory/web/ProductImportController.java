package kz.bizflow.inventory.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import kz.bizflow.common.csv.ImportReport;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.inventory.service.ProductImportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@Tag(name = "Склад: импорт номенклатуры")
public class ProductImportController {

    private final ProductImportService importer;

    public ProductImportController(ProductImportService importer) {
        this.importer = importer;
    }

    @PostMapping(value = "/api/products/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    @Operation(summary = "Импорт товаров из CSV; dryRun=true — только проверка без сохранения")
    public ImportReport.Result importProducts(@RequestPart("file") MultipartFile file,
                                              @RequestParam(defaultValue = "false") boolean dryRun) throws IOException {
        if (file.isEmpty()) {
            throw ApiException.badRequest("Файл не выбран");
        }
        return importer.importCsv(file.getBytes(), dryRun);
    }

    @GetMapping("/api/products/import/template")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    @Operation(summary = "Шаблон CSV для импорта товаров")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("bizflow-products-template.csv", StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(importer.template());
    }
}
