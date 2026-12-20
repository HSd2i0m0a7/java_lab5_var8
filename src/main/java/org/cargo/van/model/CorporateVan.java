package org.cargo.van.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.cargo.van.exception.InvalidVanException;

@Getter
@ToString(callSuper = true)
@SuperBuilder
@EqualsAndHashCode(callSuper = true)
public class CorporateVan extends Van {
    private final int activeLicensesCount;

    public CorporateVan(String modelName, double basePrice, String sizeModel, int activeLicensesCount, double clientBalance) {
        super(modelName, basePrice, sizeModel, clientBalance);
        if (activeLicensesCount < 1) {
            throw new InvalidVanException("Число лицензий не может быть меньше 1: " + activeLicensesCount);
        }
        this.activeLicensesCount = activeLicensesCount;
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

        double singleLicensePrice = (getBasePrice() * sizeMultiplier) + calculateLoadersTotal();
        double finalPrice = singleLicensePrice * activeLicensesCount;
        return Math.round(finalPrice * 100.0) / 100.0;
    }
}