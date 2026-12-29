import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import controllers.ShellController;

public final class GUIMain {
    public static void main(String[] args) { Application.launch(Window.class, args); }

    public static final class Window extends Application {
        private ShellController controller;
        @Override public void start(Stage stage) throws Exception {
            var loader = new FXMLLoader(GUIMain.class.getResource("/Shell.fxml"));
            var bounds = Screen.getPrimary().getVisualBounds();
            Scene scene = new Scene(loader.load(), Math.min(1270, bounds.getWidth() - 36),
                    Math.min(820, bounds.getHeight() - 70));
            scene.getStylesheets().add(GUIMain.class.getResource("/styles.css").toExternalForm());
            controller = loader.getController();
            stage.setMinWidth(Math.min(990, bounds.getWidth()));
            stage.setMinHeight(Math.min(620, bounds.getHeight()));
            stage.setTitle("Pitwall  •  Motorsport Championship");
            stage.setScene(scene);
            stage.show();
            controller.start();
        }
        @Override public void stop() { if (controller != null) controller.close(); }
    }
}
