package org.cargo.van;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson;
import org.cargo.van.billing.VanLogistics;
import org.cargo.van.exception.*;
import org.cargo.van.repository.VanRepository;
import org.cargo.van.service.impl.EmailNotification;
import org.cargo.van.web.VanController;

import java.util.Map;

public class VanServiceWebApp {
    private static final String JDBC_URL = "jdbc:h2:./data/vanlogistics_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";

    public static void main(String[] args) {
        VanRepository repository = new VanRepository(JDBC_URL, DB_USER, DB_PASSWORD);
        repository.initDatabase();
        VanLogistics billing = new VanLogistics(new EmailNotification(), repository);
        VanController controller = new VanController(billing);

        Javalin app = Javalin.create(config -> {
            config.http.defaultContentType = "application/json; charset=utf-8";
            config.jsonMapper(new JavalinJackson().updateMapper(mapper -> {
                mapper.registerModule(new JavaTimeModule());
                mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            }));
        });

        app.get("/api/subscriptions", controller::getAll);
        app.get("/api/subscriptions/vip", controller::getVip);
        app.post("/api/subscriptions", controller::create);
        app.post("/api/billing/pay", controller::pay);

        app.exception(InvalidVanException.class,        (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(InvalidEmailException.class,      (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(InvalidPhoneException.class,      (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(InvalidLoaderServiceException.class,(e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(DuplicateVanException.class,      (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(InsufficientFundsException.class, (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(IllegalArgumentException.class,   (e, ctx) -> ctx.status(400).json(Map.of("error", e.getMessage())));
        app.exception(VanNotFoundException.class,       (e, ctx) -> ctx.status(404).json(Map.of("error", e.getMessage())));
        app.exception(DataAccessException.class,        (e, ctx) -> ctx.status(500).json(Map.of("error", "Ошибка БД: " + e.getMessage())));
        app.exception(Exception.class,                  (e, ctx) -> ctx.status(500).json(Map.of("error", "Внутренняя ошибка сервера: " + e.getMessage())));

        app.start(8080);
        System.out.println("VanLogistics REST API запущен: http://localhost:8080/api/subscriptions");
    }
}