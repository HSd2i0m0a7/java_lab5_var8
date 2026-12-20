package org.cargo.van.model;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import lombok.EqualsAndHashCode;
import org.cargo.van.exception.InvalidPromoCodeException;

import java.util.regex.Pattern;

@Getter
@ToString
@EqualsAndHashCode
public class PromoCode {
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9\\-]+$");

    private final String code;
    private final double discountPercent;

    @Builder
    public PromoCode(String code, double discountPercent) {
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            throw new InvalidPromoCodeException("Код пустой или содержит некорректные символы (пробелы): '" + code + "'");
        }
        if (discountPercent < 0 || discountPercent > 100) {
            throw new InvalidPromoCodeException("Скидка вне разумных пределов [0..100]: " + discountPercent);
        }
        this.code = code;
        this.discountPercent = discountPercent;
    }
}