package br.controle.hy300;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;

/** O tablet se apresenta ao projetor como teclado Bluetooth (HID). */
public class MainActivity extends Activity {
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice projetor;
    private TextView status;

    // Relatorio 1: teclado. Relatorio 2: teclas de midia (volume, inicio, voltar).
    private static final int[] DESC = {
        0x05,0x01, 0x09,0x06, 0xA1,0x01, 0x85,0x01,
        0x05,0x07, 0x19,0xE0, 0x29,0xE7, 0x15,0x00, 0x25,0x01, 0x75,0x01, 0x95,0x08, 0x81,0x02,
        0x75,0x08, 0x95,0x01, 0x81,0x01,
        0x05,0x08, 0x19,0x01, 0x29,0x05, 0x75,0x01, 0x95,0x05, 0x91,0x02,
        0x75,0x03, 0x95,0x01, 0x91,0x01,
        0x05,0x07,
        0x19,0x00, 0x29,0x65, 0x15,0x00, 0x25,0x65, 0x75,0x08, 0x95,0x06, 0x81,0x00,
        0xC0,
        0x05,0x0C, 0x09,0x01, 0xA1,0x01, 0x85,0x02,
        0x15,0x00, 0x26,0xFF,0x03, 0x19,0x00, 0x2A,0xFF,0x03, 0x75,0x10, 0x95,0x01, 0x81,0x00,
        0xC0
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setGravity(Gravity.CENTER);
        tela.addView(botao("Este aparelho e o TABLET (controle)", v -> modoTablet()));
        tela.addView(botao("Este aparelho e o PROJETOR HY300", v -> modoProjetor()));
        setContentView(tela);
    }

    private void modoTablet() {
        montarTela();
        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE}, 1);
        } else {
            iniciar();
        }
    }

    private void modoProjetor() {
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setGravity(Gravity.CENTER);
        TextView passos = new TextView(this);
        passos.setTextSize(20);
        passos.setPadding(32, 32, 32, 32);
        passos.setText("1. No tablet, abra este app, escolha TABLET e toque em Parear.\n"
                + "2. Aqui, abra o Bluetooth e procure novos aparelhos.\n"
                + "3. Escolha o tablet e confirme o codigo nos dois.\n"
                + "4. No tablet, toque em Conectar e escolha o projetor.");
        tela.addView(passos);
        tela.addView(botao("Abrir Bluetooth", v -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, "Abra Configuracoes > Bluetooth pelo menu do projetor",
                        Toast.LENGTH_LONG).show();
            }
        }));
        setContentView(tela);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        for (int x : r) {
            if (x != PackageManager.PERMISSION_GRANTED) {
                status.setText("Permita o acesso ao Bluetooth e abra o app de novo");
                return;
            }
        }
        if (r.length > 0) iniciar();
    }

    private void iniciar() {
        adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            status.setText("Ligue o Bluetooth e abra o app de novo");
            return;
        }
        boolean ok = adapter.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int perfil, BluetoothProfile proxy) {
                hid = (BluetoothHidDevice) proxy;
                registrar();
            }
            public void onServiceDisconnected(int perfil) { hid = null; }
        }, BluetoothProfile.HID_DEVICE);
        if (!ok) status.setText("Este tablet nao suporta teclado Bluetooth");
    }

    private void registrar() {
        byte[] d = new byte[DESC.length];
        for (int i = 0; i < d.length; i++) d[i] = (byte) DESC[i];
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Controle HY300", "Controle remoto", "Controle",
                BluetoothHidDevice.SUBCLASS1_COMBO, d);
        hid.registerApp(sdp, null, null, getMainExecutor(), new BluetoothHidDevice.Callback() {
            @Override
            public void onAppStatusChanged(BluetoothDevice dev, boolean registrado) {
                status.setText(registrado ? "Pronto. Toque em Conectar"
                        : "Controle desativado. Abra o app de novo");
            }
            @Override
            public void onGetReport(BluetoothDevice dev, byte tipo, byte id, int tamanho) {
                if (tipo == BluetoothHidDevice.REPORT_TYPE_INPUT && (id == 1 || id == 2)) {
                    hid.replyReport(dev, tipo, id, new byte[id == 1 ? 8 : 2]);
                } else {
                    hid.reportError(dev, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
                }
            }
            @Override
            public void onSetReport(BluetoothDevice dev, byte tipo, byte id, byte[] dados) {
                hid.reportError(dev, BluetoothHidDevice.ERROR_RSP_SUCCESS);
            }
            @Override
            public void onConnectionStateChanged(BluetoothDevice dev, int estado) {
                if (estado == BluetoothProfile.STATE_CONNECTED) {
                    projetor = dev;
                    status.setText("Conectado: " + dev.getName());
                } else if (estado == BluetoothProfile.STATE_DISCONNECTED) {
                    projetor = null;
                    status.setText("Desconectado");
                }
            }
        });
    }

    private void montarTela() {
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setGravity(Gravity.CENTER);
        status = new TextView(this);
        status.setText("Iniciando...");
        status.setTextSize(20);
        status.setGravity(Gravity.CENTER);
        status.setPadding(16, 16, 16, 32);
        tela.addView(status);

        linha(tela, botao("Parear", v -> startActivity(
                        new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE))),
                botao("Conectar", v -> escolher()));
        linha(tela, null, tecla("▲", 1, 0x52), null);
        linha(tela, tecla("◀", 1, 0x50), tecla("OK", 1, 0x28), tecla("▶", 1, 0x4F));
        linha(tela, null, tecla("▼", 1, 0x51), null);
        linha(tela, tecla("Voltar", 2, 0x224), tecla("Início", 2, 0x223),
                tecla("Play/Pausa", 2, 0xCD));
        linha(tela, tecla("Vol −", 2, 0xEA), tecla("Mudo", 2, 0xE2), tecla("Vol +", 2, 0xE9));

        ScrollView rolagem = new ScrollView(this);
        rolagem.setFillViewport(true);
        rolagem.addView(tela);
        setContentView(rolagem);
    }

    private void linha(LinearLayout tela, View... itens) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER);
        int lado = (int) (100 * getResources().getDisplayMetrics().density);
        for (View v : itens) {
            l.addView(v != null ? v : new View(this),
                    new LinearLayout.LayoutParams(lado, lado * 3 / 4));
        }
        tela.addView(l);
    }

    private Button botao(String texto, View.OnClickListener acao) {
        Button b = new Button(this);
        b.setText(texto);
        b.setOnClickListener(acao);
        return b;
    }

    private Button tecla(String texto, int relatorio, int codigo) {
        return botao(texto, v -> enviar(relatorio, codigo));
    }

    private void enviar(int relatorio, int codigo) {
        if (hid == null || projetor == null) {
            Toast.makeText(this, "Conecte ao projetor primeiro", Toast.LENGTH_SHORT).show();
            return;
        }
        byte[] aperta = new byte[relatorio == 1 ? 8 : 2];
        if (relatorio == 1) {
            aperta[2] = (byte) codigo;
        } else {
            aperta[0] = (byte) codigo;
            aperta[1] = (byte) (codigo >> 8);
        }
        hid.sendReport(projetor, relatorio, aperta);
        BluetoothDevice alvo = projetor;
        int tamanho = aperta.length;
        status.postDelayed(() -> { // solta a tecla um instante depois
            if (hid != null) hid.sendReport(alvo, relatorio, new byte[tamanho]);
        }, 80);
    }

    private void escolher() {
        if (hid == null) return;
        ArrayList<BluetoothDevice> lista = new ArrayList<>(adapter.getBondedDevices());
        String[] nomes = new String[lista.size()];
        for (int i = 0; i < nomes.length; i++) nomes[i] = lista.get(i).getName();
        AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle("Escolha o HY300");
        if (nomes.length == 0) d.setMessage("Nenhum aparelho pareado. Toque em Parear primeiro.");
        else d.setItems(nomes, (x, i) -> hid.connect(lista.get(i)));
        d.show();
    }

    @Override
    protected void onDestroy() {
        if (hid != null) {
            hid.unregisterApp();
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
        }
        super.onDestroy();
    }
}
