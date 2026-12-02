package com.system.accounting;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

public class LoginController {

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label errorLabel;

    @FXML
    private void handleLogin(ActionEvent event) {
        String username = usernameField != null ? usernameField.getText() : "";
        String password = passwordField != null ? passwordField.getText() : "";

        // Hardcoded credentials
        if ("admin".equals(username) && "password123".equals(password)) {
            try {
                Stage currentStage = (Stage) ((Node) event.getSource()).getScene().getWindow();

                App app = new App();
                app.showMainDashboard(currentStage);

            } catch (Exception e) {
                e.printStackTrace();
                if (errorLabel != null) {
                    errorLabel.setText("Error loading dashboard!");
                }
            }
        } else {
            if (errorLabel != null) {
                errorLabel.setText("Invalid username or password!");
            } else {
                System.out.println("Invalid login attempt.");
            }
        }
    }

    @FXML
    private void handleCreateAccount(ActionEvent event) {
        showInfoDialog(
                "Account Registration Unavailable",
                "Self-service registration is disabled in this local build.",
                "Use the local administrator demo credentials to sign in:\nUsername: admin\nPassword: password123");
    }

    @FXML
    private void handleChangePassword(ActionEvent event) {
        showInfoDialog(
                "Change Password",
                "Password changes are managed outside this local demo screen.",
                "This build uses fixed local credentials (admin / password123) and does not persist password updates.");
    }

    @FXML
    private void handleForgotPassword(ActionEvent event) {
        showInfoDialog(
                "Forgot Password",
                "Local Demo Credentials",
                "Sign in using:\nUsername: admin\nPassword: password123");
    }

    private void showInfoDialog(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }
}