package org.cargo.van;

import net.datafaker.Faker;
import org.cargo.van.billing.VanLogistics;
import org.cargo.van.exception.DuplicateVanException;
import org.cargo.van.exception.InsufficientFundsException;
import org.cargo.van.exception.InvalidEmailException;
import org.cargo.van.exception.InvalidVanException;
import org.cargo.van.exception.LoaderServiceExpiredException;
import org.cargo.van.exception.VanNotFoundException;
import org.cargo.van.model.CorporateVan;
import org.cargo.van.model.LoaderService;
import org.cargo.van.model.PromoCode;
import org.cargo.van.model.UserVan;
import org.cargo.van.model.Van;
import org.cargo.van.repository.VanRepository;
import org.cargo.van.service.NotificationService;
import org.cargo.van.service.impl.EmailNotification;
import org.cargo.van.service.impl.SmsNotification;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

public class Main {
    private static final String JDBC_URL = "jdbc:h2:./data/vanlogistics_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";

    public static void main(String[] args) {
        VanRepository repository = new VanRepository(JDBC_URL, DB_USER, DB_PASSWORD);
        repository.initDatabase();

        NotificationService emailService = new EmailNotification();
        NotificationService smsService = new SmsNotification();
        VanLogistics emailBilling = new VanLogistics(emailService, repository);
        VanLogistics smsBilling = new VanLogistics(smsService, repository);

        if (emailBilling.getTotalOrdersCount() == 0) {
            generateTestClients(emailBilling, 30);
        } else {
            System.out.println("[Система] Данные успешно загружены из существующего файла БД H2.");
        }

        System.out.println("\nъьъь СТАТИСТИКА ИЗ БАЗЫ ДАННЫХ H2 ьъьъ");
        System.out.println("Всего аренд в БД: " + emailBilling.getTotalOrdersCount());
        System.out.println("Общая прогнозируемая выручка: " + emailBilling.calculateTotalRevenue() + " руб.");
        System.out.println("Количество фургонов класса LARGE: " + emailBilling.countBySizeModel("LARGE"));

        List<Van> vipClients = emailBilling.findVipClients(10000.0);
        System.out.println("VIP-клиентов (чек > 10000 руб.): " + vipClients.size());
        vipClients.stream()
                .limit(5)
                .forEach(van -> System.out.printf("  * %s [%s] — %.2f руб. (услуг: %d)%n",
                        van.getModelName(), van.getSizeModel(), van.calculateFinalPrice(), van.getAppliedLoaders().size()));

        System.out.println("\nРаспределение по классам фургонов:");
        emailBilling.groupVansBySizeModel()
                .forEach((size, vans) -> System.out.printf("  - Класс %s: %d шт.%n", size, vans.size()));

        System.out.println("\nьь УВЕДОМЛЕНИЯ ПЕРВЫМ 10 КЛИЕНТАМ (EMAIL/SMS ЧЕРЕЗ ОДНОГО) ъъ");
        List<Van> firstTen = repository.findAll().stream().limit(10).toList();
        for (int i = 0; i < firstTen.size(); i++) {
            Van van = firstTen.get(i);
            try {
                if (i % 2 == 0) {
                    emailBilling.processOrder(van, van.getClientEmail());
                } else {
                    smsBilling.processOrder(van, van.getClientPhone());
                }
            } catch (InsufficientFundsException e) {
                System.out.println("[Перехвачено исключение]: " + e.getMessage());
            }
        }

        System.out.println("\nъъъ ПРОВЕРКА ИСКЛЮЧЕНИЙ ььь");
        try {
            emailBilling.processOrderByEmail("unknown@cargo.ru");
        } catch (VanNotFoundException | InsufficientFundsException e) {
            System.out.println("[Перехвачено проверяемое исключение]: " + e.getMessage());
        }
        try {
            emailBilling.registerVan("bad-email", new UserVan("Тест", 1000.0));
        } catch (DuplicateVanException | InvalidEmailException e) {
            System.out.println("[Перехвачено исключение]: " + e.getMessage());
        }
        try {
            new UserVan("Фургон-призрак", -500.0);
        } catch (InvalidVanException e) {
            System.out.println("[Перехвачено непроверяемое исключение]: " + e.getMessage());
        }
        System.out.println("Записей в БД после невалидных регистраций: "
                + emailBilling.getTotalOrdersCount() + " (невалидные в базу НЕ попали)");

        System.out.println("\nъ ПОЛНЫЙ СПИСОК АРЕНД В БД H2 (первые 5) ъ");
        repository.findAll().stream().limit(5).forEach(System.out::println);

        emailBilling.shutdownNotificationExecutor();
        smsBilling.shutdownNotificationExecutor();
    }

    private static void generateTestClients(VanLogistics billing, int count) {
        Faker faker = new Faker(new Locale("ru"));
        String[] sizes = {"SMALL", "MEDIUM", "LARGE"};
        String[] loaderNames = {"Грузчик-тележка", "Бригада-2", "Такелажник", "Кран-манипулятор"};

        for (int i = 0; i < count; i++) {
            String email = "user_" + i + "_" + faker.internet().emailAddress();
            String phone = "+7" + faker.number().digits(10);
            String size = sizes[faker.random().nextInt(sizes.length)];
            double basePrice = faker.number().randomDouble(2, 2000, 6000);

            Van van;
            if (i % 5 == 0) {
                van = CorporateVan.builder()
                        .modelName(faker.company().name())
                        .basePrice(basePrice)
                        .sizeModel(size)
                        .clientBalance(faker.number().numberBetween(100_000, 1_000_000))
                        .activeLicensesCount(faker.number().numberBetween(2, 10))
                        .build();
            } else {
                van = UserVan.builder()
                        .modelName(faker.vehicle().model())
                        .basePrice(basePrice)
                        .sizeModel(size)
                        .clientBalance(faker.number().numberBetween(20_000, 500_000))
                        .build();

                int loadersCount = faker.number().numberBetween(1, 4);
                for (int j = 0; j < loadersCount; j++) {
                    try {
                        van.addLoader(LoaderService.builder()
                                .serviceName(loaderNames[faker.random().nextInt(loaderNames.length)] + "-" + faker.number().digits(3))
                                .pricePerHour(faker.number().numberBetween(300, 1500))
                                .expirationDate(LocalDate.now().plusMonths(faker.number().numberBetween(1, 12)))
                                .build());
                    } catch (LoaderServiceExpiredException e) {
                        System.err.println("Не должно случиться: " + e.getMessage());
                    }
                }
                if (faker.bool().bool()) {
                    van.setAppliedPromo(PromoCode.builder()
                            .code("VAN" + faker.number().digits(2))
                            .discountPercent(faker.number().numberBetween(10, 30))
                            .build());
                }
            }
            van.setClientPhone(phone);
            try {
                billing.registerVan(email, van);
            } catch (DuplicateVanException e) {
                System.err.println("Не должно случиться (email уникальны): " + e.getMessage());
            }
        }
        System.out.println("[Система] Сгенерировано и сохранено в БД клиентов: " + count);
    }
}