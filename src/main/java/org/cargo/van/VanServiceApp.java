package org.cargo.van;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.cargo.van.billing.VanLogistics;
import org.cargo.van.repository.VanRepository;
import org.cargo.van.service.impl.EmailNotification;
import org.cargo.van.ui.MainController;

public class VanServiceApp extends Application {

    private static final String JDBC_URL = "jdbc:h2:./data/vanlogistics_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";

    private VanLogistics billing;

    @Override
    public void init() {
        VanRepository repository = new VanRepository(JDBC_URL, DB_USER, DB_PASSWORD);
        repository.initDatabase();
        this.billing = new VanLogistics(new EmailNotification(), repository);
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/main_view.fxml"));
        Parent root = loader.load();

        MainController controller = loader.getController();
        controller.setBilling(billing);

        primaryStage.setTitle("VanLogistics — Панель оператора грузового каршеринга");
        Scene scene = new Scene(root);
        primaryStage.setScene(scene);

        //
        primaryStage.setMaximized(true);
        //

        primaryStage.setMinWidth(900);
        primaryStage.setMinHeight(550);

        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}