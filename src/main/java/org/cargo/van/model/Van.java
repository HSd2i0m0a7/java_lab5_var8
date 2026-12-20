package org.cargo.van.model;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.cargo.van.exception.InvalidVanException;
import org.cargo.van.exception.LoaderServiceExpiredException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@ToString
@SuperBuilder
@EqualsAndHashCode
public abstract class Van {
    protected static final double MULTIPLIER_SMALL = 1.00;
    protected static final double MULTIPLIER_MEDIUM = 1.35;
    protected static final double MULTIPLIER_LARGE = 1.80;

    private final String modelName;
    private final double basePrice;
    private final String sizeModel;
    private final double clientBalance;

    @Builder.Default
    private final List<LoaderService> appliedLoaders = new ArrayList<>();

    @Setter
    private PromoCode appliedPromo;

    @Setter
    private String clientEmail;

    @Setter
    private String clientPhone;

    protected Van(String modelName, double basePrice, String sizeModel, double clientBalance) {
        if (basePrice <= 0) {
            throw new InvalidVanException("Базовая стоимость аренды должна быть больше нуля! Передано: " + basePrice);
        }
        if (modelName == null || modelName.isBlank()) {
            throw new InvalidVanException("Имя модели фургона не может быть пустым!");
        }
        this.modelName = modelName;
        this.basePrice = basePrice;
        this.sizeModel = sizeModel != null ? sizeModel.toUpperCase() : "SMALL";
        this.clientBalance = clientBalance;
        this.appliedLoaders = new ArrayList<>();
    }

    public void addLoader(LoaderService loader) throws LoaderServiceExpiredException {
        if (loader == null) {
            throw new IllegalArgumentException("Нельзя добавить пустую услугу (null)!");
        }
        if (loader.getExpirationDate() != null && loader.getExpirationDate().isBefore(LocalDate.now())) {
            throw new LoaderServiceExpiredException("Услуга '" + loader.getServiceName() + "' просрочена с " + loader.getExpirationDate());
        }
        appliedLoaders.add(loader);
    }

    protected double calculateLoadersTotal() {
        return appliedLoaders.stream()
                .mapToDouble(LoaderService::getPricePerHour)
                .sum();
    }

    protected double applyPromoDiscount(double price) {
        if (appliedPromo == null) {
            return price;
        }
        double safePercent = Math.max(0.0, Math.min(100.0, appliedPromo.getDiscountPercent()));
        return price * (1.0 - safePercent / 100.0);
    }

    public abstract double calculateFinalPrice();
}