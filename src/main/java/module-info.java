module com.drfits.ports.portsgui {
    requires javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;
    requires java.logging;
    requires jdk.management;
    requires java.desktop;
    requires java.prefs;
    requires atlantafx.base;
    requires org.kordamp.ikonli.core;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.feather;
    requires com.fasterxml.jackson.databind;

    opens com.drfits.ports.portsgui.ui to javafx.fxml;
    opens com.drfits.ports.portsgui.ui.ports to javafx.fxml;
    opens com.drfits.ports.portsgui.ui.search to javafx.fxml;
    opens com.drfits.ports.portsgui.ui.guard to javafx.fxml;
    opens com.drfits.ports.portsgui.ui.toast to javafx.fxml;
    opens com.drfits.ports.portsgui.ui.components to javafx.fxml;

    exports com.drfits.ports.portsgui;
}
