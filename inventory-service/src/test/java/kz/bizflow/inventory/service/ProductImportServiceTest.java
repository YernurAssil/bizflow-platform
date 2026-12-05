package kz.bizflow.inventory.service;

import kz.bizflow.common.csv.ImportReport;
import kz.bizflow.inventory.domain.Category;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.repository.CategoryRepository;
import kz.bizflow.inventory.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductImportServiceTest {

    private ProductRepository products;
    private CategoryRepository categories;
    private ProductImportService service;

    @BeforeEach
    void setUp() {
        products = mock(ProductRepository.class);
        categories = mock(CategoryRepository.class);
        service = new ProductImportService(products, categories);
        when(products.findBySkuIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(products.findByBarcode(anyString())).thenReturn(Optional.empty());
        when(products.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        when(categories.findByNameIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(categories.save(any(Category.class))).thenAnswer(inv -> {
            Category c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 7L);
            return c;
        });
    }

    private ImportReport.Result run(String csv) {
        return service.importCsv(csv.getBytes(StandardCharsets.UTF_8), false);
    }

    @Test
    void createsNewProductsAndCategoryOnce() {
        ImportReport.Result r = run("Артикул;Наименование;Категория;Цена закупки;Цена продажи;Мин. остаток\n"
                + "chm-010;Гель 2 л;Бытовая химия;2 100;2900;20\n"
                + "CHM-011;Мыло;бытовая химия;100;150,5;\n");

        assertThat(r.created()).isEqualTo(2);
        assertThat(r.errors()).isEmpty();
        verify(categories, times(1)).save(any(Category.class));
        ArgumentCaptor<Product> saved = ArgumentCaptor.forClass(Product.class);
        verify(products, times(2)).save(saved.capture());
        Product first = saved.getAllValues().get(0);
        assertThat(first.getSku()).isEqualTo("CHM-010");
        assertThat(first.getCategoryId()).isEqualTo(7L);
        assertThat(first.getPurchasePrice()).isEqualByComparingTo("2100");
        assertThat(saved.getAllValues().get(1).getSalePrice()).isEqualByComparingTo("150.5");
    }

    @Test
    void updatesExistingProductButKeepsWeightedAverageCost() {
        Product existing = new Product();
        existing.setId(3L);
        existing.setSku("FOD-002");
        existing.setName("Масло");
        existing.setPurchasePrice(new BigDecimal("3900"));
        existing.setSalePrice(new BigDecimal("5000"));
        when(products.findBySkuIgnoreCase("FOD-002")).thenReturn(Optional.of(existing));

        ImportReport.Result r = run("sku;name;purchase_price;sale_price\nFOD-002;Масло подсолнечное 5 л;1;5200\n");

        assertThat(r.updated()).isEqualTo(1);
        assertThat(existing.getName()).isEqualTo("Масло подсолнечное 5 л");
        assertThat(existing.getSalePrice()).isEqualByComparingTo("5200");
        assertThat(existing.getPurchasePrice()).isEqualByComparingTo("3900");
    }

    @Test
    void skipsInvalidRowsAndReportsLineNumbers() {
        ImportReport.Result r = run("Артикул;Наименование;Цена продажи\n"
                + "A-1;Товар;100\n"
                + "A-1;Дубль;100\n"
                + "A-2;Без цены;\n"
                + "A-3;Минус;-5\n"
                + ";Без артикула;10\n"
                + "A-4;Текст;сто\n");

        assertThat(r.created()).isEqualTo(1);
        assertThat(r.skipped()).isEqualTo(5);
        assertThat(r.errors()).extracting(ImportReport.RowError::line).containsExactly(3, 4, 5, 6, 7);
        assertThat(r.errors().get(0).message()).contains("повторяется");
        assertThat(r.errors().get(1).message()).contains("цена продажи");
    }
}
