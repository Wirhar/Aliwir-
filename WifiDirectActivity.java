package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Экран сопряжения Wi-Fi Direct (перенос из Mealse + доработки Aliwir).
 *
 * ★ Новое относительно Mealse: - долгий тап по подключённому контакту → меню: 🔐 выдать/отозвать доступ к внутреннему файловому менеджеру (RemoteFsAuth), ✏️ переименовать контакт (NodeManager), 💬 открыть чат для передачи файлов (ChatActivity); - кнопка внизу → внутренний файловый менеджер.
 *
 * Принятые файлы чата сохраняются MessageReceiver'ом в getFilesDir()/messenger/attachments/<convId>/ — видно в ФМ («📦 Приложение»).
 */
public class WifiDirectActivity extends BaseActivity {

  private static final String TAG = "WifiDirectActivity";
  private static final int REQ_WIFI_DIRECT_PERMISSIONS = 1002;

  // ===== Views =====
  private TextView tvStatus;
  private Button btnDiscover, btnDisconnect, btnOpenFileManager;
  private ListView listWifiPeers;

  // ===== Wi-Fi Direct =====
  private WifiDirectManager wifiDirectManager;
  private WifiDirectPeerAdapter wifiPeerAdapter;
  private WifiDirectManager.Listener listener;

  private static final int REQ_CALL_PERMISSIONS = 1003; // 1002 занят WD-разрешениями
  private Button btnWifiCall;
  private Intent pendingCallIntent;

  // ===== Менеджеры =====
  private MealseLogger log;
  private NodeManager nodeManager;
  private RemoteFsAuth remoteFsAuth;

  private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
    Thread t = new Thread(r, "WifiDirectActivity");
    t.setDaemon(true);
    return t;
  });

  // ============================================================
  // Lifecycle
  // ============================================================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    log = MealseLogger.get(this, TAG);
    log.log("══ onCreate START ══");

    try {
      setContentView(R.layout.activity_wifi_direct);

      tvStatus = findViewById(R.id.tv_wifi_direct_status);
      btnDiscover = findViewById(R.id.btn_wifi_direct_discover);
      btnDisconnect = findViewById(R.id.btn_wifi_direct_disconnect);
      listWifiPeers = findViewById(R.id.list_wifi_peers);
      btnOpenFileManager = findViewById(R.id.btn_open_file_manager);

      nodeManager = new NodeManager(this);
      remoteFsAuth = new RemoteFsAuth(this);
      wifiDirectManager = ((MealseApp) getApplication()).getWifiDirectManager();

      if (wifiDirectManager == null || !wifiDirectManager.isWifiDirectSupported()) {
        log.warn("Wi-Fi Direct недоступен на этом устройстве");
        tvStatus.setText("Wi-Fi Direct недоступен на этом устройстве");
        tvStatus.setTextColor(0xFFE53E3E);
        btnDiscover.setEnabled(false);
        btnDisconnect.setEnabled(false);
        return;
      }

      if (!wifiDirectManager.isOpened()) {
        if (!wifiDirectManager.open()) {
          tvStatus.setText("Ошибка инициализации Wi-Fi Direct");
          tvStatus.setTextColor(0xFFE53E3E);
          return;
        }
      }

      wifiPeerAdapter = new WifiDirectPeerAdapter(this);
      listWifiPeers.setAdapter(wifiPeerAdapter);

      // Клик — подключение (выбор роли GO/клиент)
      listWifiPeers.setOnItemClickListener(
          (parent, view, position, id) -> onPeerSelected(wifiPeerAdapter.getItem(position)));

      // ★ Долгий тап по подключённому контакту — меню доступа/имени/чата
      listWifiPeers.setOnItemLongClickListener((parent, view, position, id) -> {
        onPeerLongClicked(wifiPeerAdapter.getItem(position));
        return true;
      });

      btnDiscover.setOnClickListener(v -> onDiscoverClicked());
      btnDisconnect.setOnClickListener(v -> onDisconnectClicked());

      // ★ Кнопка внизу: внутренний файловый менеджер
      btnOpenFileManager
          .setOnClickListener(v -> startActivity(new Intent(this, FileManagerActivity.class)));

      btnWifiCall = findViewById(R.id.btn_wifi_call);
      if (btnWifiCall != null)
        btnWifiCall.setOnClickListener(v -> onWifiCallClicked());

      subscribeListener();
      updateStatusFromState();

      log.log("══ onCreate END ══");
    } catch (Exception e) {
      log.logError("onCreate", e);
      Toast.makeText(this, "Ошибка запуска: " + e.getMessage(), Toast.LENGTH_LONG).show();
      finish();
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    try {
      if (wifiDirectManager != null && wifiDirectManager.isWifiDirectSupported()
          && wifiDirectManager.isOpened()) {
        updateStatusFromState();
      }
    } catch (Exception e) {
      log.logError("onResume", e);
    }
  }

  @Override
  protected void onDestroy() {
    try {
      unsubscribeListener();
    } catch (Exception ignored) {
    }
    executor.shutdownNow();
    super.onDestroy();
  }

  // ============================================================
  // Подписка на события Wi-Fi Direct
  // ============================================================

  private void subscribeListener() {
    if (listener != null || wifiDirectManager == null)
      return;
    listener = new WifiDirectManager.Listener() {
      @Override
      public void onPeersChanged(List<WifiDirectManager.Peer> peers) {
        runOnUiThread(() -> wifiPeerAdapter.replaceAll(peers));
      }

      @Override
      public void onDiscoveryStarted() {
        runOnUiThread(() -> {
          tvStatus.setText("Поиск устройств...");
          tvStatus.setTextColor(0xFFDD6B20);
        });
      }

      @Override
      public void onDiscoveryStopped() {
        runOnUiThread(() -> updateStatusFromState());
      }

      @Override
      public void onConnected(WifiDirectManager.Peer remote, boolean isGroupOwner) {
        runOnUiThread(() -> {
          if (remote == null)
            return;
          String role = isGroupOwner ? "Group Owner" : "клиент";
          String name = remote.deviceName != null ? remote.deviceName : "пир";
          tvStatus.setText("🟢 Подключено: " + name + " (" + role + ")");
          tvStatus.setTextColor(0xFF38A169);
          btnDisconnect.setEnabled(true);
          saveWifiDirectNode(remote, isGroupOwner);
          Toast
              .makeText(WifiDirectActivity.this,
                  "Подключено. Долгий тап по устройству — доступ, имя, чат", Toast.LENGTH_LONG)
              .show();
        });
      }

      @Override
      public void onDisconnected() {
        runOnUiThread(() -> {
          tvStatus.setText("Не подключено");
          tvStatus.setTextColor(0xFF4A5568);
          btnDisconnect.setEnabled(false);
        });
      }

      @Override
      public void onSignal(String json) {
        // Маршрутизация сигналов (message/file_chunk/звонки) — в MealseApp
      }

      @Override
      public void onError(String message) {
        runOnUiThread(() -> {
          tvStatus.setText("⚠ " + message);
          tvStatus.setTextColor(0xFFE53E3E);
        });
      }
    };
    wifiDirectManager.addListener(listener);
  }

  private void unsubscribeListener() {
    if (wifiDirectManager != null && listener != null) {
      wifiDirectManager.removeListener(listener);
    }
    listener = null;
  }

  private void updateStatusFromState() {
    if (wifiDirectManager != null && wifiDirectManager.isConnected()) {
      WifiDirectManager.Peer rp = wifiDirectManager.getRemotePeer();
      String name = rp != null && rp.deviceName != null ? rp.deviceName : "пир";
      String role = wifiDirectManager.isGroupOwner() ? "Group Owner" : "клиент";
      tvStatus.setText("🟢 Подключено: " + name + " (" + role + ")");
      tvStatus.setTextColor(0xFF38A169);
      btnDisconnect.setEnabled(true);
    } else {
      tvStatus.setText("Не подключено. Нажмите «Найти»");
      tvStatus.setTextColor(0xFF4A5568);
      btnDisconnect.setEnabled(false);
    }
  }

  // ============================================================
  // Поиск / подключение / отключение
  // ============================================================

  private void onDiscoverClicked() {
    if (wifiDirectManager == null)
      return;
    if (!wifiDirectManager.isOpened()) {
      if (!wifiDirectManager.open()) {
        Toast.makeText(this, "Wi-Fi Direct не инициализирован", Toast.LENGTH_SHORT).show();
        return;
      }
      subscribeListener();
    }
    if (!wifiDirectManager.hasPermissions()) {
      requestPermissionsIfNeeded();
      return;
    }
    log.log("onDiscoverClicked: startDiscovery");
    wifiDirectManager.startDiscovery();
  }

  private void onPeerSelected(WifiDirectManager.Peer peer) {
    if (peer == null || wifiDirectManager == null)
      return;
    if (wifiDirectManager.isConnected()) {
      Toast.makeText(this, "Уже подключено к другому устройству", Toast.LENGTH_SHORT).show();
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("Подключиться к "
            + (peer.deviceName != null ? peer.deviceName : peer.deviceAddress) + "?")
        .setMessage("Выберите роль этого устройства в группе.\n\n"
            + "• Group Owner — этот девайс будет «хостом» (создаёт группу).\n"
            + "• Клиент — этот девайс подключится к группе.\n\n"
            + "На двух устройствах роли должны быть РАЗНЫМИ.")
        .setPositiveButton("Я Group Owner", (d, w) -> {
          wifiDirectManager.connect(peer, true);
          tvStatus.setText("Подключение к " + peer.deviceName + " (GO)...");
          tvStatus.setTextColor(0xFFDD6B20);
        }).setNeutralButton("Я клиент", (d, w) -> {
          wifiDirectManager.connect(peer, false);
          tvStatus.setText("Подключение к " + peer.deviceName + " (клиент)...");
          tvStatus.setTextColor(0xFFDD6B20);
        }).setNegativeButton("Отмена", null).show();
  }

  private void onDisconnectClicked() {
    if (wifiDirectManager == null)
      return;
    log.log("onDisconnectClicked: forceRemoveGroup + close + open");
    try {
      unsubscribeListener();
      wifiDirectManager.forceRemoveGroup((success, message) -> {
        log.log("forceRemoveGroup: success=" + success + ", msg=" + message);
        try {
          wifiDirectManager.close();
        } catch (Exception ignored) {
        }
        boolean ok = wifiDirectManager.open();
        log.log("reopen=" + ok);
        subscribeListener();
        runOnUiThread(() -> {
          tvStatus.setText(ok ? "Отключено. Нажмите «Найти»" : "Ошибка переинициализации");
          tvStatus.setTextColor(ok ? 0xFF4A5568 : 0xFFE53E3E);
          btnDisconnect.setEnabled(false);
          wifiPeerAdapter.replaceAll(null);
        });
      });
    } catch (Exception e) {
      log.logError("onDisconnectClicked", e);
      subscribeListener();
    }
  }

  // ============================================================
  // ★ Долгий тап: меню контакта (доступ / имя / чат)
  // ============================================================

  private void onPeerLongClicked(WifiDirectManager.Peer peer) {
    if (peer == null)
      return;
    TrustedNode node = findNodeForPeer(peer);
    if (node == null) {
      Toast.makeText(this, "Сначала подключитесь к этому устройству", Toast.LENGTH_SHORT).show();
      return;
    }
    showNodeMenu(node);
  }

  private TrustedNode findNodeForPeer(WifiDirectManager.Peer peer) {
    try {
      if (peer.deviceAddress != null) {
        TrustedNode n = nodeManager.findByIpPort(peer.deviceAddress, 0);
        if (n != null)
          return n;
      }
      if (peer.deviceId != null && !peer.deviceId.isEmpty()) {
        for (TrustedNode n : nodeManager.findAllByDeviceId(peer.deviceId)) {
          if (n.getMode() == TrustedNode.Mode.WIFI_DIRECT)
            return n;
        }
      }
    } catch (Exception e) {
      log.logError("findNodeForPeer", e);
    }
    return null;
  }

  private void showNodeMenu(TrustedNode node) {
    boolean granted = remoteFsAuth.isGranted(node.getKey());
    String[] items = { granted ? "🚫 Отозвать доступ к файлам" : "🔐 Разрешить доступ к файлам",
        "✏️ Переименовать контакт", "💬 Открыть чат (передача файлов)" };
    new AlertDialog.Builder(this).setTitle(node.getName() != null ? node.getName() : "Контакт")
        .setItems(items, (d, w) -> {
          if (w == 0)
            toggleFileAccess(node);
          else if (w == 1)
            askRenameNode(node);
          else if (w == 2)
            openChatWithNode(node);
        }).setNegativeButton("Отмена", null).show();
  }

  /** Выдача/отзыв доступа к внутреннему файловому менеджеру этого устройства. */
  private void toggleFileAccess(TrustedNode node) {
    boolean granted = remoteFsAuth.isGranted(node.getKey());
    boolean ok = granted ? remoteFsAuth.revokeAccess(node.getKey())
        : remoteFsAuth.grantAccess(node.getKey());
    Toast.makeText(this,
        ok ? (granted ? "Доступ отозван" : "✅ Доступ к файлам разрешён") : "Ошибка сохранения",
        Toast.LENGTH_SHORT).show();
  }

  private void askRenameNode(TrustedNode node) {
    EditText input = new EditText(this);
    input.setText(node.getName());
    new AlertDialog.Builder(this).setTitle("Имя контакта").setView(input)
        .setPositiveButton("Сохранить", (d, w) -> {
          String name = input.getText().toString().trim();
          if (name.isEmpty()) {
            Toast.makeText(this, "Имя пустое", Toast.LENGTH_SHORT).show();
            return;
          }
          node.setName(name);
          boolean ok = nodeManager.saveNode(node);
          Toast.makeText(this, ok ? "✅ Переименовано" : "Ошибка сохранения", Toast.LENGTH_SHORT)
              .show();
        }).setNegativeButton("Отмена", null).show();
    boolean ok = nodeManager.saveNode(node);
    if (ok && wifiPeerAdapter != null) {
      wifiPeerAdapter.notifyDataSetChanged();
    }
  }

  /** Открывает (создавая при необходимости) PRIVATE-чат с контактом. */
  private void openChatWithNode(TrustedNode node) {
    String fp = node.getFingerprint();
    if (fp == null || fp.isEmpty()) {
      Toast.makeText(this, "Нет fingerprint — дождитесь установки соединения", Toast.LENGTH_SHORT)
          .show();
      return;
    }
    executor.execute(() -> {
      try {
        ConversationRepository convRepo = new ConversationRepository(this);
        ParticipantRepository partRepo = new ParticipantRepository(this);
        Conversation conv = convRepo.getOrCreatePrivate(fp,
            node.getName() != null ? node.getName() : "Контакт");
        if (conv == null) {
          runOnUiThread(
              () -> Toast.makeText(this, "Не удалось создать диалог", Toast.LENGTH_SHORT).show());
          return;
        }

        // Участники: self (OWNER) + контакт (MEMBER) — иначе sendText/sendFile
        // не найдут получателя (targets=0). Аналог ensureParticipants из MessageReceiver.
        if (partRepo.countByConversation(conv.getId()) == 0) {
          String selfFp = new SecureAuthManager(this).getDeviceFingerprint();
          String selfDeviceId = DeviceInfoHelper.getDeviceId(this);
          partRepo.add(conv.getId(), null, selfFp, selfDeviceId, "Я", ParticipantRole.OWNER);
          partRepo.add(conv.getId(), node.getKey(), fp, node.getDeviceId(),
              node.getName() != null ? node.getName() : "Контакт", ParticipantRole.MEMBER);
        }

        String convId = conv.getId();
        runOnUiThread(() -> {
          Intent i = new Intent(this, ChatActivity.class);
          i.putExtra(ChatActivity.EXTRA_CONVERSATION_ID, convId);
          startActivity(i);
        });
      } catch (Exception e) {
        log.logError("openChatWithNode", e);
        runOnUiThread(
            () -> Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show());
      }
    });
  }

  // ============================================================
  // Сохранение узла (порт из Mealse)
  // ============================================================

  private void saveWifiDirectNode(WifiDirectManager.Peer peer, boolean isGroupOwner) {
    if (peer == null || TextUtils.isEmpty(peer.deviceAddress) || nodeManager == null)
      return;
    try {
      String mac = peer.deviceAddress;
      String deviceId = peer.deviceId != null ? peer.deviceId : "";
      String fingerprint = peer.fingerprint != null ? peer.fingerprint : "";
      String ipv6 = peer.ipv6 != null ? peer.ipv6 : "";

      TrustedNode existing = nodeManager.findByIpPort(mac, 0);
      String id = existing != null ? existing.getId()
          : "wifidirect_" + Long.toHexString(System.currentTimeMillis());

      // ★ Сохраняем пользовательское имя, если контакт переименовали,
      // иначе peer.deviceName затирает его при каждом переподключении.
      String name;
      if (existing != null && existing.getName() != null && !existing.getName().isEmpty()) {
        name = existing.getName();
      } else {
        name = peer.deviceName != null ? peer.deviceName : "Wi-Fi Direct пир";
      }

      TrustedNode node = new TrustedNode(id, name, mac, 0, deviceId, fingerprint);
      node.setMode(TrustedNode.Mode.WIFI_DIRECT);
      node.setGatewayIp(null);
      node.setGatewayPort(0);
      if (!ipv6.isEmpty())
        node.setIpv6Address(ipv6);

      // ★ Сохраняем выданный доступ к файлам, иначе новый TrustedNode
      // сбрасывает fileAccessGranted в false при каждом переподключении.
      if (existing != null) {
        node.setFileAccessGranted(existing.isFileAccessGranted());
      }

      boolean saved = nodeManager.saveNode(node);
      log.log("saveWifiDirectNode: " + (saved ? "OK" : "FAIL") + ", key=" + node.getKey()
          + ", name=" + name + ", access=" + node.isFileAccessGranted());
    } catch (Exception e) {
      log.logError("saveWifiDirectNode", e);
    }
  }

  // ============================================================
  // ★ Звонок по Wi-Fi Direct
  // ============================================================

  private void onWifiCallClicked() {
    if (wifiDirectManager == null || !wifiDirectManager.isConnected()) {
      Toast.makeText(this, "Сначала подключитесь к устройству по Wi-Fi Direct", Toast.LENGTH_SHORT)
          .show();
      return;
    }
    WifiDirectManager.Peer remote = wifiDirectManager.getRemotePeer();
    if (remote == null || remote.deviceAddress == null || remote.deviceAddress.isEmpty()) {
      Toast.makeText(this, "Не удалось определить собеседника", Toast.LENGTH_SHORT).show();
      return;
    }
    TrustedNode node = nodeManager.findByIpPort(remote.deviceAddress, 0);
    if (node == null) {
      saveWifiDirectNode(remote, false); // узел с fingerprint из handshake
      node = nodeManager.findByIpPort(remote.deviceAddress, 0);
    }
    if (node == null) {
      Toast.makeText(this, "Узел не сохранён — переподключитесь", Toast.LENGTH_SHORT).show();
      return;
    }
    // newCallIntent сам проставит target_mode=WIFI_DIRECT, ip=MAC, fingerprint, node_id
    startCallWithPermissions(CallActivity.newCallIntent(this, node));
  }

  /** Runtime-запрос камеры/микрофона перед звонком (обязателен). */
  private void startCallWithPermissions(Intent callIntent) {
    java.util.List<String> need = new java.util.ArrayList<>();
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
      need.add(Manifest.permission.RECORD_AUDIO);
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
      need.add(Manifest.permission.CAMERA);
    if (need.isEmpty()) {
      startActivity(callIntent);
      return;
    }
    pendingCallIntent = callIntent;
    requestPermissions(need.toArray(new String[0]), REQ_CALL_PERMISSIONS);
  }

  // ============================================================
  // Runtime-разрешения (порт из Mealse)
  // ============================================================

  private void requestPermissionsIfNeeded() {
    if (wifiDirectManager != null && wifiDirectManager.hasPermissions())
      return;
    String[] perms;
    if (Build.VERSION.SDK_INT >= 33) {
      perms = new String[] { "android.permission.NEARBY_WIFI_DEVICES" };
    } else {
      perms = new String[] { Manifest.permission.ACCESS_FINE_LOCATION };
    }
    requestPermissions(perms, REQ_WIFI_DIRECT_PERMISSIONS);
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQ_CALL_PERMISSIONS) {
      boolean all = grantResults.length > 0;
      for (int r : grantResults)
        if (r != PackageManager.PERMISSION_GRANTED) {
          all = false;
          break;
        }
      if (all && pendingCallIntent != null)
        startActivity(pendingCallIntent);
      else
        Toast.makeText(this, "Для звонка нужны микрофон и камера", Toast.LENGTH_SHORT).show();
      pendingCallIntent = null;
      return;
    }
    if (requestCode == REQ_WIFI_DIRECT_PERMISSIONS) {
      boolean granted = grantResults.length > 0
          && grantResults[0] == PackageManager.PERMISSION_GRANTED;
      if (granted) {
        tvStatus.setText("Готово. Нажмите «Найти»");
        tvStatus.setTextColor(0xFF4A5568);
      } else {
        tvStatus.setText("⚠ Разрешения отклонены — поиск невозможен");
        tvStatus.setTextColor(0xFFE53E3E);
      }
    }
  }
}