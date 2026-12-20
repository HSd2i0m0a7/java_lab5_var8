package org.cargo.van.ui;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import org.cargo.van.billing.VanLogistics;
import org.cargo.van.exception.*;
import org.cargo.van.model.CorporateVan;
import org.cargo.van.model.LoaderService;
import org.cargo.van.model.UserVan;
import org.cargo.van.model.Van;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class MainController {

    // Таблица
    @FXML private TableView<Van> vansTable;
    @FXML private TableColumn<Van, Void>   indexCol;
    @FXML private TableColumn<Van, String> emailCol;
    @FXML private TableColumn<Van, String> phoneCol;
    @FXML private TableColumn<Van, String> ownerCol;
    @FXML private TableColumn<Van, String> typeCol;
    @FXML private TableColumn<Van, String> sizeCol;
    @FXML private TableColumn<Van, Double> priceCol;
    @FXML private TableColumn<Van, String> loadersCol;
    @FXML private TableColumn<Van, String> statusCol;

    // Быстрая оплата
    @FXML private TextField payEmailField;

    // Форма регистрации
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField ownerField;
    @FXML private ComboBox<String> typeCombo;
    @FXML private ComboBox<String> sizeCombo;
    @FXML private TextField priceField;
    @FXML private TextField licensesField;
    @FXML private CheckBox cbCrew;
    @FXML private CheckBox cbTeam;
    @FXML private CheckBox cbRigger;

    // Аналитика
    @FXML private Label totalClientsLabel;
    @FXML private Label totalRevenueLabel;
    @FXML private Label largeCountLabel;

    private VanLogistics billing;
    private final ObservableList<Van> tableData = FXCollections.observableArrayList();
    private final Set<String> paidEmails = new HashSet<>(); // хранит оплаченные email в рамках сессии

    public void setBilling(VanLogistics billing) {
        this.billing = billing;
        refreshData();
    }

    @FXML
    public void initialize() {
        typeCombo.setItems(FXCollections.observableArrayList("USER", "CORPORATE"));
        typeCombo.setValue("USER");
        sizeCombo.setItems(FXCollections.observableArrayList("SMALL", "MEDIUM", "LARGE"));
        sizeCombo.setValue("MEDIUM");

        // Активация поля лицензий только для CORPORATE
        typeCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            boolean isCorp = "CORPORATE".equals(newVal);
            licensesField.setDisable(!isCorp);
            if (!isCorp) licensesField.setText("1");
        });

        // Клик по строке таблицы — email попадает в поле оплаты
        vansTable.getSelectionModel().selectedItemProperty().addListener((obs, oldSel, newSel) -> {
            if (newSel != null && newSel.getClientEmail() != null) {
                payEmailField.setText(newSel.getClientEmail());
            }
        });

        // Настройка колонок
        indexCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : String.valueOf(getIndex() + 1));
            }
        });

        emailCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getClientEmail()));
        phoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getClientPhone()));
        ownerCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getModelName()));
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue() instanceof CorporateVan ? "Корпоративная" : "Личная"));
        sizeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSizeModel()));
        priceCol.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().calculateFinalPrice()));

        loadersCol.setCellValueFactory(c -> {
            List<LoaderService> loaders = c.getValue().getAppliedLoaders();
            String text = (loaders == null || loaders.isEmpty())
                    ? "—"
                    : loaders.stream().map(LoaderService::getServiceName).collect(Collectors.joining(", "));
            return new SimpleStringProperty(text);
        });

        statusCol.setCellValueFactory(c -> {
            String email = c.getValue().getClientEmail();
            boolean paid = email != null && paidEmails.contains(email.toLowerCase());
            return new SimpleStringProperty(paid ? "Оплачено" : "Не оплачено");
        });
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(status);
                    if ("Оплачено".equals(status)) {
                        setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #c62828;");
                    }
                }
            }
        });

        vansTable.setItems(tableData);
    }

    @FXML
    private void handleRegister() {
        try {
            String email = emailField.getText().trim();
            if (email.isEmpty()) throw new InvalidEmailException("Email клиента не может быть пустым!");

            String phone = phoneField.getText().trim();
            if (phone.isEmpty() || !VanLogistics.PHONE_PATTERN.matcher(phone).matches()) {
                throw new InvalidPhoneException("Некорректный номер телефона: '"
                        + (phone.isEmpty() ? "(не указан)" : phone)
                        + "'. Пример корректного: +7 999 123-45-67.");
            }
            String owner = ownerField.getText().trim();
            String type  = typeCombo.getValue();
            String size  = sizeCombo.getValue();
            double basePrice = Double.parseDouble(priceField.getText().trim());

            Van van;
            if ("CORPORATE".equals(type)) {
                int licenses = Integer.parseInt(licensesField.getText().trim());
                van = CorporateVan.builder()
                        .modelName(owner).basePrice(basePrice).sizeModel(size)
                        .clientBalance(1_000_000.0).activeLicensesCount(licenses).build();
            } else {
                van = UserVan.builder()
                        .modelName(owner).basePrice(basePrice).sizeModel(size)
                        .clientBalance(100_000.0).build();
            }

            if (cbCrew.isSelected())   addLoaderIfValid(van, "Грузчик-тележка", 500.0);
            if (cbTeam.isSelected())   addLoaderIfValid(van, "Бригада-2",       900.0);
            if (cbRigger.isSelected()) addLoaderIfValid(van, "Такелажник",     1500.0);

            van.setClientPhone(phone);
            billing.registerVan(email, van);

            clearForm();
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Успех",
                    "Аренда для " + email + " успешно зарегистрирована!");
        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.WARNING, "Ошибка ввода",
                    "Проверьте корректность чисел (цена и количество лицензий).");
        } catch (InvalidVanException | InvalidEmailException | InvalidPhoneException | DataAccessException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка регистрации", e.getMessage());
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка регистрации", e.getMessage());
        }
    }

    private void addLoaderIfValid(Van van, String name, double price) {
        try {
            van.addLoader(LoaderService.builder()
                    .serviceName(name)
                    .pricePerHour(price)
                    .expirationDate(LocalDate.now().plusMonths(6))
                    .build());
        } catch (LoaderServiceExpiredException e) {
            System.err.println(e.getMessage());
        }
    }

    @FXML
    private void handlePay() {
        try {
            String email = payEmailField.getText().trim();
            if (email.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Внимание",
                        "Выберите клиента в таблице или введите Email.");
                return;
            }
            billing.processOrderByEmail(email);
            paidEmails.add(email.toLowerCase());
            refreshData();
            showAlert(Alert.AlertType.INFORMATION, "Оплата проведена",
                    "Оплата для " + email + " успешно выполнена. Уведомление отправлено!");
        } catch (VanNotFoundException | InsufficientFundsException e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка оплаты", e.getMessage());
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Ошибка", e.getMessage());
        }
    }

    private void refreshData() {
        if (billing == null) return;
        tableData.setAll(billing.getAllVans());
        totalClientsLabel.setText("Клиентов в базе: " + billing.getTotalOrdersCount());
        totalRevenueLabel.setText(String.format("Прогнозируемая выручка: %.2f руб.",
                billing.calculateTotalRevenue()));
        largeCountLabel.setText("Больших фур (LARGE): " + billing.countBySizeModel("LARGE"));
    }

    private void clearForm() {
        emailField.clear();
        phoneField.clear();
        ownerField.clear();
        priceField.clear();
        licensesField.setText("1");
        cbCrew.setSelected(false);
        cbTeam.setSelected(false);
        cbRigger.setSelected(false);
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}