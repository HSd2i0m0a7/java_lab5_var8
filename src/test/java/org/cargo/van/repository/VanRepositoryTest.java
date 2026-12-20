package org.cargo.van.repository;

import org.cargo.van.billing.VanLogistics;
import org.cargo.van.exception.VanNotFoundException;
import org.cargo.van.model.CorporateVan;
import org.cargo.van.model.LoaderService;
import org.cargo.van.model.PromoCode;
import org.cargo.van.model.UserVan;
import org.cargo.van.model.Van;
import org.cargo.van.service.impl.EmailNotification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class VanRepositoryTest {

    private static final String TEST_JDBC_URL = "jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1";
    private VanRepository repository;
    private VanLogistics billing;

    @BeforeEach
    void setUp() throws Exception {
        repository = new VanRepository(TEST_JDBC_URL, "sa", "");
        repository.initDatabase();
        try (Connection conn = DriverManager.getConnection(TEST_JDBC_URL, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM van_loaders");
            stmt.execute("DELETE FROM vans");
        }
        billing = new VanLogistics(new EmailNotification(), repository);
    }

    @Test
    @DisplayName("Полный цикл Save & Load: UserVan с услугами и промокодом")
    void shouldSaveAndLoadUserVanWithOptionsAndPromo() throws Exception {
        // Arrange: 500*1.35=675 +100+200=975, скидка 20% -> 780
        UserVan original = UserVan.builder()
                .modelName("ГАЗель Бизнес").basePrice(500.0)
                .sizeModel("MEDIUM").clientBalance(100_000.0).build();
        original.addLoader(LoaderService.builder().serviceName("Грузчик-тележка").pricePerHour(100.0)
                .expirationDate(LocalDate.now().plusMonths(1)).build());
        original.addLoader(LoaderService.builder().serviceName("Бригада-2").pricePerHour(200.0)
                .expirationDate(LocalDate.now().plusMonths(1)).build());
        original.setAppliedPromo(PromoCode.builder().code("VAN20").discountPercent(20.0).build());
        original.setClientPhone("+79991234567");
        double expectedPrice = original.calculateFinalPrice();

        // Act
        billing.registerVan("ivan@sky.ru", original);
        Van loaded = repository.findByEmail("ivan@sky.ru");

        // Assert
        assertNotNull(loaded, "Аренда должна быть найдена в БД");
        assertInstanceOf(UserVan.class, loaded);
        assertEquals("ГАЗель Бизнес", loaded.getModelName());
        assertEquals(2, loaded.getAppliedLoaders().size(), "Обе услуги должны загрузиться из второй таблицы");
        assertNotNull(loaded.getAppliedPromo(), "Промокод должен восстановиться");
        assertEquals("+79991234567", loaded.getClientPhone(), "Телефон должен восстановиться из БД");
        assertEquals(expectedPrice, loaded.calculateFinalPrice(), 0.01, "Цена после загрузки из БД равна исходной");
    }

    @Test
    @DisplayName("Save & Load CorporateVan с лицензиями и услугой")
    void shouldSaveAndLoadCorporateVan() throws Exception {
        // Arrange: (400*1.0 + 50) * 4 = 1800
        CorporateVan corp = CorporateVan.builder()
                .modelName("Volvo FH").basePrice(400.0).sizeModel("SMALL")
                .clientBalance(1_000_000.0).activeLicensesCount(4).build();
        corp.addLoader(LoaderService.builder().serviceName("Такелажник-777").pricePerHour(50.0)
                .expirationDate(LocalDate.now().plusMonths(2)).build());

        // Act
        billing.registerVan("corp@vector.ru", corp);
        Van loaded = repository.findByEmail("corp@vector.ru");

        // Assert
        assertNotNull(loaded);
        assertInstanceOf(CorporateVan.class, loaded);
        assertEquals(4, ((CorporateVan) loaded).getActiveLicensesCount());
        assertEquals(1800.0, loaded.calculateFinalPrice(), 0.01);
    }

    @Test
    @DisplayName("Поиск несуществующего email -> VanNotFoundException")
    void shouldThrowWhenEmailNotInDatabase() {
        assertThrows(VanNotFoundException.class, () -> billing.processOrderByEmail("missing@sky.ru"));
    }
}