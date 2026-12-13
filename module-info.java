module com.tsc.mediamagicmasher {
    requires javafx.controls;
    requires javafx.fxml;

    opens com.tsc.mediamagicmasher to javafx.fxml;
    exports com.tsc.mediamagicmasher;
}
