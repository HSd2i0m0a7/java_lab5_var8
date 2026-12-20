package org.cargo.van.model;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.cargo.van.exception.InvalidLoaderServiceException;

import java.time.LocalDate;
import java.util.regex.Pattern;

@Getter
@ToString
@EqualsAndHashCode
@NoArgsConstructor   // нужен Jackson для десериализации из JSON
public class LoaderService {
    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-zА-Яа-яЁё0-9\\-]+$");
    private static final double MAX_PRICE_PER_HOUR = 10000.0;

    private String serviceName;
    private double pricePerHour;
    private LocalDate expirationDate;

    @Builder
    public LoaderService(String serviceName, double pricePerHour, LocalDate expirationDate) {
        setServiceName(serviceName);
        setPricePerHour(pricePerHour);
        this.expirationDate = expirationDate;
    }

    public void setServiceName(String serviceName) {
        if (serviceName == null || !NAME_PATTERN.matcher(serviceName).matches()) {
            throw new InvalidLoaderServiceException("Имя услуги пустое или содержит некорректные символы: '" + serviceName + "'");
        }
        this.serviceName = serviceName;
    }

    public void setPricePerHour(double pricePerHour) {
        if (pricePerHour < 0 || pricePerHour > MAX_PRICE_PER_HOUR) {
            throw new InvalidLoaderServiceException("Цена вне пределов [0.." + MAX_PRICE_PER_HOUR + "]: " + pricePerHour);
        }
        this.pricePerHour = pricePerHour;
    }

    public void setExpirationDate(LocalDate expirationDate) {
        this.expirationDate = expirationDate;
    }
}