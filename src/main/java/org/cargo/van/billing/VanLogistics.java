package org.cargo.van.billing;

import lombok.RequiredArgsConstructor;
import org.cargo.van.exception.*;
import org.cargo.van.model.Van;
import org.cargo.van.repository.VanRepository;
import org.cargo.van.service.NotificationService;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class VanLogistics {
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[\\w.+-]+@[\\w-]+\\.[\\w.-]+$", Pattern.UNICODE_CHARACTER_CLASS);
    public static final Pattern PHONE_PATTERN =
            Pattern.compile("^(\\+7|8)([\\s\\-()]?\\d){10}$");

    private final NotificationService notificationService;
    private final VanRepository repository;

    public void registerVan(String email, Van van) throws DuplicateVanException {
        if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new InvalidEmailException("Email не прошел валидацию: '" + email + "'");
        }
        String phone = van.getClientPhone();
        if (phone != null && !phone.isBlank()
                && !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new InvalidPhoneException("Некорректный номер телефона: '" + phone
                    + "'. Ожидается формат +7XXXXXXXXXX или 8XXXXXXXXXX.");
        }
        if (repository.findByEmail(email) != null) {
            throw new DuplicateVanException("Клиент с email " + email + " уже зарегистрирован в системе!");
        }
        van.setClientEmail(email);
        repository.save(email, van);
    }

    public void processOrderByEmail(String email) throws VanNotFoundException, InsufficientFundsException {
        Van van = repository.findByEmail(email);
        if (van == null) {
            throw new VanNotFoundException("Пользователь с email " + email + " не найден в базе данных!");
        }
        chargeAndNotify(van, email);
    }

    public void processOrder(Van van, String contact) throws InsufficientFundsException {
        chargeAndNotify(van, contact);
    }

    private void chargeAndNotify(Van van, String contact) throws InsufficientFundsException {
        double finalPrice = van.calculateFinalPrice();
        if (finalPrice > van.getClientBalance()) {
            throw new InsufficientFundsException("Клиенту '" + van.getModelName() + "' не хватает средств: счет "
                    + finalPrice + " руб., баланс " + van.getClientBalance() + " руб.");
        }
        String message = String.format("Счет оплачен. Фургон [%s], класс [%s]. Списано: %.2f руб.",
                van.getModelName(), van.getSizeModel(), finalPrice);
        java.util.concurrent.CompletableFuture.runAsync(
                () -> notificationService.sendNotification(message, contact),
                notificationExecutor
        );
    }

    public List<Van> getAllVans() {
        return repository.findAll();
    }

    public List<Van> findVipClients(double minAmount) {
        return repository.findAll().stream()
                .filter(van -> van.calculateFinalPrice() > minAmount)
                .toList();
    }

    public double calculateTotalRevenue() {
        double total = repository.findAll().stream()
                .mapToDouble(Van::calculateFinalPrice)
                .sum();
        return Math.round(total * 100.0) / 100.0;
    }

    public long countBySizeModel(String sizeModel) {
        return repository.findAll().stream()
                .filter(van -> van.getSizeModel().equalsIgnoreCase(sizeModel))
                .count();
    }

    public Map<String, List<Van>> groupVansBySizeModel() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(Van::getSizeModel));
    }

    public Van findVanByEmail(String email) throws VanNotFoundException {
        Van van = repository.findByEmail(email);
        if (van == null) {
            throw new VanNotFoundException("Пользователь с email " + email + " не найден в базе данных!");
        }
        return van;
    }

    public void shutdownNotificationExecutor() {
        notificationExecutor.shutdown();
        try {
            if (!notificationExecutor.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS)) {
                notificationExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }


    //
    private final java.util.concurrent.ExecutorService notificationExecutor =
            java.util.concurrent.Executors.newFixedThreadPool(3);

    public int getTotalOrdersCount() {
        return repository.findAll().size();
    }
}