package org.cargo.van.service.impl;

import org.cargo.van.service.NotificationService;

public class EmailNotification implements NotificationService {
    @Override
    public void sendNotification(String message, String recipient) {
        System.out.println("[" + Thread.currentThread().getName() + "] Начинаем отправку чека...");
        try {
            Thread.sleep(2000); // долгая отправка
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        System.out.printf("[%s] [EMAIL] На адрес <%s> отправлено письмо: %s%n",
                Thread.currentThread().getName(), recipient, message);
    }
}