package org.cargo.van.model;

import lombok.EqualsAndHashCode;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@ToString(callSuper = true)
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
public class UserVan extends Van {

    public UserVan(String modelName, double basePrice) {
        this(modelName, basePrice, "SMALL", 100_000.0);
    }

    public UserVan(String modelName, double basePrice, String sizeModel, double clientBalance) {
        super(modelName, basePrice, sizeModel, clientBalance);
    }

    @Override
    public double calculateFinalPrice() {
        final double sizeMultiplier = switch (getSizeModel()) {
            case "SMALL" -> MULTIPLIER_SMALL;
            case "MEDIUM" -> MULTIPLIER_MEDIUM;
            case "LARGE" -> MULTIPLIER_LARGE;
            default -> {
                System.out.println("[Администратор] Неизвестный класс фургона: " + getSizeModel() + ". Применен базовый коэффициент.");
                yield MULTIPLIER_SMALL;
            }
        };

        double totalPrice = (getBasePrice() * sizeMultiplier) + calculateLoadersTotal();
        totalPrice = applyPromoDiscount(totalPrice);   // промокод применяется физлицам
        return Math.round(totalPrice * 100.0) / 100.0;
    }
}