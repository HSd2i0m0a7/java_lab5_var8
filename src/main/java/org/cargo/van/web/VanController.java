package org.cargo.van.web;

import io.javalin.http.Context;
import org.cargo.van.billing.VanLogistics;
import org.cargo.van.exception.InvalidVanException;
import org.cargo.van.exception.LoaderServiceExpiredException;
import org.cargo.van.model.CorporateVan;
import org.cargo.van.model.LoaderService;
import org.cargo.van.model.UserVan;
import org.cargo.van.model.Van;
import org.cargo.van.web.dto.CreateVanRequest;
import org.cargo.van.web.dto.PaymentRequest;

import java.util.Map;

public class VanController {
    private final VanLogistics billing;   // MVC/слои: веб общается только с сервисом

    public VanController(VanLogistics billing) {
        this.billing = billing;
    }

    // GET /api/subscriptions
    public void getAll(Context ctx) {
        ctx.status(200).json(billing.getAllVans());
    }

    // GET /api/subscriptions/vip?min=10000
    public void getVip(Context ctx) {
        String minParam = ctx.queryParam("min");
        double minPrice = 10000.0;
        if (minParam != null && !minParam.isBlank()) {
            try {
                minPrice = Double.parseDouble(minParam);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Параметр 'min' должен быть числом");
            }
        }
        ctx.status(200).json(billing.findVipClients(minPrice));
    }

    // POST /api/subscriptions
    public void create(Context ctx) throws Exception {
        CreateVanRequest req = ctx.bodyAsClass(CreateVanRequest.class);
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            throw new InvalidVanException("Поле 'email' обязательно для заполнения");
        }

        Van van;
        if ("CORPORATE".equalsIgnoreCase(req.getType())) {
            van = CorporateVan.builder()
                    .modelName(req.getOwnerName()).basePrice(req.getBasePrice())
                    .sizeModel(req.getSizeModel()).clientBalance(1_000_000.0)
                    .activeLicensesCount(req.getLicensesCount()).build();
        } else if ("USER".equalsIgnoreCase(req.getType())) {
            van = UserVan.builder()
                    .modelName(req.getOwnerName()).basePrice(req.getBasePrice())
                    .sizeModel(req.getSizeModel()).clientBalance(100_000.0).build();
        } else {
            throw new InvalidVanException("Неизвестный тип: " + req.getType() + ". Ожидается USER или CORPORATE");
        }

        if (req.getLoaders() != null) {
            for (LoaderService loader : req.getLoaders()) {
                try {
                    van.addLoader(loader);
                } catch (LoaderServiceExpiredException e) {
                    throw new IllegalArgumentException(e.getMessage());
                }
            }
        }
        van.setClientPhone(req.getPhone());
        billing.registerVan(req.getEmail(), van);   // DuplicateVanException -> 400

        ctx.status(201).json(Map.of(
                "message", "Аренда успешно зарегистрирована",
                "email", req.getEmail(),
                "totalPrice", van.calculateFinalPrice()
        ));
    }

    // POST /api/billing/pay
    public void pay(Context ctx) throws Exception {
        PaymentRequest req = ctx.bodyAsClass(PaymentRequest.class);
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            throw new IllegalArgumentException("Укажите 'email' для проведения оплаты");
        }
        Van van = billing.findVanByEmail(req.getEmail());   // 404, если нет
        double amount = van.calculateFinalPrice();
        billing.processOrderByEmail(req.getEmail());
        ctx.status(200).json(Map.of(
                "status", "PAID",
                "message", "Оплата для " + req.getEmail() + " успешно проведена",
                "chargedAmount", amount
        ));
    }
}