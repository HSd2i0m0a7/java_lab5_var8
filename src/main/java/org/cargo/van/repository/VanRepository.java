package org.cargo.van.repository;

import lombok.RequiredArgsConstructor;
import org.cargo.van.exception.DataAccessException;
import org.cargo.van.exception.LoaderServiceExpiredException;
import org.cargo.van.model.CorporateVan;
import org.cargo.van.model.LoaderService;
import org.cargo.van.model.PromoCode;
import org.cargo.van.model.UserVan;
import org.cargo.van.model.Van;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class VanRepository {
    private final String jdbcUrl;
    private final String user;
    private final String password;

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, user, password);
    }

    /** Читает schema.sql из resources и создает таблицы при старте. */
    public void initDatabase() {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("schema.sql")) {
            if (is == null) {
                throw new DataAccessException("Файл schema.sql не найден в папке resources");
            }
            String sqlScript = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))
                    .lines()
                    .collect(Collectors.joining("\n"));

            try (Connection conn = getConnection();
                 Statement stmt = conn.createStatement()) {
                for (String query : sqlScript.split(";")) {
                    if (!query.isBlank()) {
                        stmt.execute(query.trim());
                    }
                }
            }
        } catch (DataAccessException e) {
            throw e;
        } catch (Exception e) {
            throw new DataAccessException("Ошибка при инициализации базы данных", e);
        }
    }

    public void save(String email, Van van) {
        String mergeVanSql = """
                MERGE INTO vans (email, phone, model_name, van_type, size_model, base_price, client_balance, licenses_count, promo_code, promo_discount)
                KEY (email)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String deleteLoadersSql = "DELETE FROM van_loaders WHERE van_email = ?";
        String insertLoaderSql = "INSERT INTO van_loaders (van_email, loader_name, loader_price, expiration_date) VALUES (?, ?, ?, ?)";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false); // начинаем транзакцию
            try (PreparedStatement vanStmt = conn.prepareStatement(mergeVanSql);
                 PreparedStatement delStmt = conn.prepareStatement(deleteLoadersSql);
                 PreparedStatement insStmt = conn.prepareStatement(insertLoaderSql)) {

                boolean isCorp = van instanceof CorporateVan;
                int licenses = isCorp ? ((CorporateVan) van).getActiveLicensesCount() : 1;

                vanStmt.setString(1, email);
                vanStmt.setString(2, van.getClientPhone() != null ? van.getClientPhone() : "");
                vanStmt.setString(3, van.getModelName());
                vanStmt.setString(4, isCorp ? "CORPORATE" : "USER");
                vanStmt.setString(5, van.getSizeModel());
                vanStmt.setDouble(6, van.getBasePrice());
                vanStmt.setDouble(7, van.getClientBalance());
                vanStmt.setInt(8, licenses);
                if (van.getAppliedPromo() != null) {
                    vanStmt.setString(9, van.getAppliedPromo().getCode());
                    vanStmt.setDouble(10, van.getAppliedPromo().getDiscountPercent());
                } else {
                    vanStmt.setString(9, null);
                    vanStmt.setDouble(10, 0.0);
                }
                vanStmt.executeUpdate();

                delStmt.setString(1, email);
                delStmt.executeUpdate();

                for (LoaderService loader : van.getAppliedLoaders()) {
                    insStmt.setString(1, email);
                    insStmt.setString(2, loader.getServiceName());
                    insStmt.setDouble(3, loader.getPricePerHour());
                    if (loader.getExpirationDate() != null) {
                        insStmt.setObject(4, loader.getExpirationDate());
                    } else {
                        insStmt.setNull(4, Types.DATE);
                    }
                    insStmt.addBatch();
                }
                insStmt.executeBatch();

                conn.commit(); // фиксируем транзакцию
            } catch (SQLException e) {
                conn.rollback(); // откатываем всё целиком
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка при сохранении аренды для " + email, e);
        }
    }

    public Van findByEmail(String email) {
        String selectSql = "SELECT * FROM vans WHERE email = ?";
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(selectSql)) {
            stmt.setString(1, email);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapRowToVan(conn, rs);
                }
                return null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка при поиске аренды по email: " + email, e);
        }
    }

    public List<Van> findAll() {
        String selectAllSql = "SELECT * FROM vans";
        List<Van> result = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(selectAllSql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                result.add(mapRowToVan(conn, rs));
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("Ошибка при получении списка всех аренд", e);
        }
    }

    private Van mapRowToVan(Connection conn, ResultSet rs) throws SQLException {
        String email = rs.getString("email");
        String phone = rs.getString("phone");
        String modelName = rs.getString("model_name");
        String vanType = rs.getString("van_type");
        String sizeModel = rs.getString("size_model");
        double basePrice = rs.getDouble("base_price");
        double clientBalance = rs.getDouble("client_balance");
        int licenses = rs.getInt("licenses_count");
        String promoCode = rs.getString("promo_code");
        double promoDiscount = rs.getDouble("promo_discount");

        Van van;
        if ("CORPORATE".equalsIgnoreCase(vanType)) {
            van = new CorporateVan(modelName, basePrice, sizeModel, licenses, clientBalance);
        } else {
            van = new UserVan(modelName, basePrice, sizeModel, clientBalance);
        }
        van.setClientEmail(email);
        van.setClientPhone(phone);
        if (promoCode != null) {
            van.setAppliedPromo(new PromoCode(promoCode, promoDiscount));
        }

        String selectLoadersSql = "SELECT loader_name, loader_price, expiration_date FROM van_loaders WHERE van_email = ?";
        try (PreparedStatement optStmt = conn.prepareStatement(selectLoadersSql)) {
            optStmt.setString(1, email);
            try (ResultSet optRs = optStmt.executeQuery()) {
                while (optRs.next()) {
                    LoaderService loader = LoaderService.builder()
                            .serviceName(optRs.getString("loader_name"))
                            .pricePerHour(optRs.getDouble("loader_price"))
                            .expirationDate(optRs.getObject("expiration_date", LocalDate.class))
                            .build();
                    try {
                        van.addLoader(loader);
                    } catch (LoaderServiceExpiredException e) {
                        System.out.println("[Система] При загрузке из БД пропущена просроченная услуга: " + e.getMessage());
                    }
                }
            }
        }
        return van;
    }
}