package org.cargo.van.billing;

import org.cargo.van.exception.InvalidPhoneException;
import org.cargo.van.exception.InvalidVanException;
import org.cargo.van.exception.LoaderServiceExpiredException;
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
import java.util.UUID;
import org.cargo.van.repository.VanRepository;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VanLogisticsTest {

    private VanLogistics logistics;

    @BeforeEach
    void setUp() {
        String testDbUrl = "jdbc:h2:mem:testdb_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1";
        VanRepository repository = new VanRepository(testDbUrl, "sa", "");
        repository.initDatabase();
        logistics = new VanLogistics(new EmailNotification(), repository);
    }

    @Test
    @DisplayName("1. Расчет цены: класс MEDIUM + 2 услуги + скидка 20%")
    void shouldCalculatePriceWithLoadersAndPromo() throws Exception {
        // Arrange: 500 * 1.35 = 675; + 100 + 200 = 975; * 0.80 = 780
        UserVan van = UserVan.builder()
                .modelName("ГАЗель Бизнес").basePrice(500.0)
                .sizeModel("MEDIUM").clientBalance(100_000.0).build();
        van.addLoader(LoaderService.builder().serviceName("Грузчик-тележка").pricePerHour(100.0)
                .expirationDate(LocalDate.now().plusMonths(1)).build());
        van.addLoader(LoaderService.builder().serviceName("Бригада-2").pricePerHour(200.0)
                .expirationDate(LocalDate.now().plusMonths(1)).build());
        van.setAppliedPromo(PromoCode.builder().code("VAN20").discountPercent(20.0).build());

        // Act
        double actual = van.calculateFinalPrice();

        // Assert
        assertEquals(780.0, actual, 0.01, "Цена должна учитывать класс, услуги и скидку 20%");
    }

    @Test
    @DisplayName("2. Исключение: отрицательная базовая цена")
    void shouldThrowWhenPriceNegative() {
        // Arrange
        double invalidPrice = -150.0;
        // Act & Assert
        assertThrows(InvalidVanException.class, () -> new UserVan("Фургон-призрак", invalidPrice),
                "Отрицательная цена должна вызывать InvalidVanException");
    }

    @Test
    @DisplayName("3. Исключение: оплата несуществующего email")
    void shouldThrowWhenEmailNotFound() {
        assertThrows(VanNotFoundException.class, () -> logistics.processOrderByEmail("ghost@cargo.ru"),
                "Оплата по отсутствующему email должна вызывать VanNotFoundException");
    }

    @Test
    @DisplayName("4. Stream API: фильтрация VIP-клиентов выше порога")
    void shouldFindOnlyVipClientsAboveThreshold() throws Exception {
        // Arrange: 300 (не VIP), 800*1.8=1440 (VIP), 400*1.0*5=2000 (VIP)
        Van regular = new UserVan("Обычный", 300.0, "SMALL", 100_000.0);
        Van vip = new UserVan("VIP", 800.0, "LARGE", 100_000.0);
        Van corp = new CorporateVan("ООО Ромашка", 400.0, "SMALL", 5, 1_000_000.0);
        logistics.registerVan("u1@test.ru", regular);
        logistics.registerVan("u2@test.ru", vip);
        logistics.registerVan("corp@test.ru", corp);

        // Act
        List<Van> vipClients = logistics.findVipClients(1000.0);

        // Assert
        assertEquals(2, vipClients.size(), "В списке должно быть ровно 2 VIP-клиента");
        assertTrue(vipClients.stream().anyMatch(v -> v.getModelName().equals("VIP")),
                "VIP-клиент должен быть в списке");
        assertTrue(vipClients.stream().anyMatch(v -> v.getModelName().equals("ООО Ромашка")),
                "Корпоративный клиент должен быть в списке");
        assertTrue(vipClients.stream().noneMatch(v -> v.getModelName().equals("Обычный")),
                "Обычный клиент с чеком 300 руб. не должен попасть в VIP");
    }

    @Test
    @DisplayName("5. Stream API: общая выручка по базе")
    void shouldCalculateTotalRevenue() throws Exception {
        // Arrange: 400 + (500 + 100 услуга) = 1000
        Van van1 = new UserVan("Клиент 1", 400.0, "SMALL", 100_000.0);
        Van van2 = new UserVan("Клиент 2", 500.0, "SMALL", 100_000.0);
        van2.addLoader(LoaderService.builder().serviceName("Грузчик-тележка").pricePerHour(100.0)
                .expirationDate(LocalDate.now().plusMonths(1)).build());
        logistics.registerVan("a@test.ru", van1);
        logistics.registerVan("b@test.ru", van2);

        // Act
        double total = logistics.calculateTotalRevenue();

        // Assert
        assertEquals(1000.0, total, 0.01, "Выручка равна сумме чеков всех клиентов");
    }

    @Test
    @DisplayName("6. Stream API: подсчет фургонов заданного класса")
    void shouldCountVansBySizeModel() throws Exception {
        // Arrange
        logistics.registerVan("a@test.ru", new UserVan("А", 1000.0, "LARGE", 100_000.0));
        logistics.registerVan("b@test.ru", new UserVan("Б", 1000.0, "LARGE", 100_000.0));
        logistics.registerVan("c@test.ru", new UserVan("В", 1000.0, "SMALL", 100_000.0));
        // Act & Assert
        assertEquals(2, logistics.countBySizeModel("LARGE"));
        assertEquals(1, logistics.countBySizeModel("SMALL"));
    }

    @Test
    @DisplayName("7. Исключение: добавление просроченной услуги грузчика")
    void shouldThrowWhenLoaderExpired() {
        // Arrange
        UserVan van = new UserVan("ГАЗель", 1000.0);
        LoaderService expired = LoaderService.builder()
                .serviceName("Просроченная-бригада").pricePerHour(300.0)
                .expirationDate(LocalDate.now().minusDays(2)).build();
        // Act & Assert
        assertThrows(LoaderServiceExpiredException.class, () -> van.addLoader(expired),
                "Просроченная услуга должна вызывать LoaderServiceExpiredException");
    }

    @Test
    @DisplayName("8. Исключение: некорректный номер телефона при регистрации")
    void shouldThrowWhenPhoneInvalid() {
        // Arrange
        UserVan van = new UserVan("ГАЗель", 1000.0);
        van.setClientPhone("+");
        // Act & Assert
        assertThrows(InvalidPhoneException.class, () -> logistics.registerVan("phone@test.ru", van),
                "Регистрация с телефоном '+' должна вызывать InvalidPhoneException");
    }
}