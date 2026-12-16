package es.pipo.luzambiente;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ClassicSerialPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
