package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MotorEditorActivity extends BaseActivity {

  private static final String TAG = "MotorEditor";
  private static final int REQ_CAMERA = 6001;
  private static final int REQ_GALLERY = 6002;
  private static final int REQ_FILE_PHOTO = 6003;
  private static final int MAX_PHOTOS = 12;
  private static final DecimalFormat df = new DecimalFormat("#.##");

  private static final String[] MOTOR_TYPES = { "Асинхронный трёхфазный", "Синхронный",
      "Двигатель постоянного тока" };
  private static final String[] CONNECTION_TYPES = { "Звезда", "Треугольник",
      "Звезда-треугольник" };
  private static final String[] IP_TYPES = { "IP20", "IP21", "IP22", "IP23", "IP43", "IP44", "IP54",
      "IP55", "IP65", "IP66" };
  private static final String[] MOUNTING_TYPES = { "На лапах (IM B3)", "На фланце (IM B5)",
      "Комбинированный (IM B35)" };

  // ★ Режимы
  private static final int MODE_VIEW = 0;
  private static final int MODE_EDIT = 1;
  private int currentMode = MODE_EDIT;

  // Views — поля
  private EditText brandInput, powerInput, efficiencyInput, powerFactorInput;
  private EditText currentStarInput, voltageStarInput, currentDeltaInput, voltageDeltaInput;
  private EditText weightInput, bearingFrontInput, bearingRearInput;
  private EditText shaftDiameterInput, shaftLengthInput;
  private EditText mountingHoleDistanceInput, mountingHoleWidthInput, mountingHoleLengthInput;
  private EditText flangeDiameterInput, centerHeightInput;
  private Spinner rpmSpinner, typeSpinner, connectionSpinner, ipSpinner, mountingSpinner;
  private Spinner operationModeSpinner, climateTypeSpinner, bearingTypeSpinner,
      excitationTypeSpinner;
  private EditText mountingHoleDiameterInput, keywayWidthInput, keywayDepthInput;
  private EditText rotorCurrentInput, rotorVoltageInput;
  private EditText armatureCurrentInput, excitationCurrentInput;
  private EditText armatureVoltageInput, excitationVoltageInput;

  // Views — кнопки
  private Button saveButton, deleteButton, addPhotosButton;
  private Button btnEdit, btnCopyAll;
  private ImageButton sectionCopyBasic, sectionCopyElectric, sectionCopyMechanic, sectionCopyMount;
  private RecyclerView photosRecyclerView;
  private View photosContainer;

  // Данные
  private MotorStorageManager storageManager;
  private MealseLogger log;
  private ElectricMotor motor;
  private String motorId;
  private boolean isNewMotor;
  private List<String> photoPaths = new ArrayList<>();
  private PhotoAdapter photoAdapter;
  private String currentPhotoPath;

  /** Все EditText для переключения режима. */
  private List<EditText> allInputs;
  /** Все Spinner для переключения режима. */
  private List<Spinner> allSpinners;

  // ============================================================
  // Lifecycle
  // ============================================================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_motor_editor);
    log = MealseLogger.get(this, TAG);

    android.widget.Toolbar toolbar = findViewById(R.id.motor_editor_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null)
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);

    storageManager = new MotorStorageManager(this);
    initViews();
    collectEditableFields();
    setupSpinners();

    motorId = getIntent().getStringExtra("motor_id");
    if (motorId != null && !motorId.isEmpty()) {
      loadMotor(motorId);
      isNewMotor = false;
      switchMode(MODE_VIEW); // ★ существующий → просмотр
    } else {
      motor = new ElectricMotor();
      isNewMotor = true;
      switchMode(MODE_EDIT); // ★ новый → редактирование
    }

    setupListeners();
    updateUI();
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    if (item.getItemId() == android.R.id.home) {
      finish();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (storageManager != null)
      storageManager.close();
  }

  // ============================================================
  // Init
  // ============================================================

  private void initViews() {
    brandInput = findViewById(R.id.editorBrand);
    powerInput = findViewById(R.id.editorPower);
    rpmSpinner = findViewById(R.id.editorRpmSpinner);
    typeSpinner = findViewById(R.id.editorMotorType);
    efficiencyInput = findViewById(R.id.editorEfficiency);
    powerFactorInput = findViewById(R.id.editorPowerFactor);
    connectionSpinner = findViewById(R.id.editorConnection);
    currentStarInput = findViewById(R.id.editorCurrentStar);
    voltageStarInput = findViewById(R.id.editorVoltageStar);
    currentDeltaInput = findViewById(R.id.editorCurrentDelta);
    voltageDeltaInput = findViewById(R.id.editorVoltageDelta);
    ipSpinner = findViewById(R.id.editorIpSpinner);
    weightInput = findViewById(R.id.editorWeight);
    mountingSpinner = findViewById(R.id.editorMounting);
    bearingFrontInput = findViewById(R.id.editorBearingFront);
    bearingRearInput = findViewById(R.id.editorBearingRear);
    shaftDiameterInput = findViewById(R.id.editorShaftDiameter);
    shaftLengthInput = findViewById(R.id.editorShaftLength);
    mountingHoleDistanceInput = findViewById(R.id.editorMountingHoleDistance);
    mountingHoleWidthInput = findViewById(R.id.editorMountingHoleWidth);
    mountingHoleLengthInput = findViewById(R.id.editorMountingHoleLength);
    flangeDiameterInput = findViewById(R.id.editorFlangeDiameter);
    centerHeightInput = findViewById(R.id.editorCenterHeight);
    operationModeSpinner = findViewById(R.id.editorOperationMode);
    climateTypeSpinner = findViewById(R.id.editorClimateType);
    bearingTypeSpinner = findViewById(R.id.editorBearingType);
    mountingHoleDiameterInput = findViewById(R.id.editorMountingHoleDiameter);
    keywayWidthInput = findViewById(R.id.editorKeywayWidth);
    keywayDepthInput = findViewById(R.id.editorKeywayDepth);
    rotorCurrentInput = findViewById(R.id.editorRotorCurrent);
    rotorVoltageInput = findViewById(R.id.editorRotorVoltage);
    excitationTypeSpinner = findViewById(R.id.editorExcitationType);
    armatureCurrentInput = findViewById(R.id.editorArmatureCurrent);
    excitationCurrentInput = findViewById(R.id.editorExcitationCurrent);
    armatureVoltageInput = findViewById(R.id.editorArmatureVoltage);
    excitationVoltageInput = findViewById(R.id.editorExcitationVoltage);

    saveButton = findViewById(R.id.editorSaveButton);
    deleteButton = findViewById(R.id.editorDeleteButton);
    addPhotosButton = findViewById(R.id.editorAddPhotos);
    photosRecyclerView = findViewById(R.id.editorPhotosRecyclerView);
    photosContainer = findViewById(R.id.editorPhotosContainer);

    btnEdit = findViewById(R.id.btnEdit);
    btnCopyAll = findViewById(R.id.btnCopyAll);
    sectionCopyBasic = findViewById(R.id.sectionCopyBasic);
    sectionCopyElectric = findViewById(R.id.sectionCopyElectric);
    sectionCopyMechanic = findViewById(R.id.sectionCopyMechanic);
    sectionCopyMount = findViewById(R.id.sectionCopyMount);

    if (photosRecyclerView != null) {
      photosRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
      photoAdapter = new PhotoAdapter(photoPaths, this::onPhotoClick, this::onPhotoDelete);
      photosRecyclerView.setAdapter(photoAdapter);
    }
  }

  /** Собирает все EditText и Spinner для массового переключения enabled/focusable. */
  private void collectEditableFields() {
    allInputs = new ArrayList<>();
    allInputs.add(brandInput);
    allInputs.add(powerInput);
    allInputs.add(efficiencyInput);
    allInputs.add(powerFactorInput);
    allInputs.add(currentStarInput);
    allInputs.add(voltageStarInput);
    allInputs.add(currentDeltaInput);
    allInputs.add(voltageDeltaInput);
    allInputs.add(weightInput);
    allInputs.add(bearingFrontInput);
    allInputs.add(bearingRearInput);
    allInputs.add(shaftDiameterInput);
    allInputs.add(shaftLengthInput);
    allInputs.add(mountingHoleDistanceInput);
    allInputs.add(mountingHoleWidthInput);
    allInputs.add(mountingHoleLengthInput);
    allInputs.add(flangeDiameterInput);
    allInputs.add(centerHeightInput);
    allInputs.add(mountingHoleDiameterInput);
    allInputs.add(keywayWidthInput);
    allInputs.add(keywayDepthInput);
    allInputs.add(rotorCurrentInput);
    allInputs.add(rotorVoltageInput);
    allInputs.add(armatureCurrentInput);
    allInputs.add(excitationCurrentInput);
    allInputs.add(armatureVoltageInput);
    allInputs.add(excitationVoltageInput);

    allSpinners = new ArrayList<>();
    allSpinners.add(rpmSpinner);
    allSpinners.add(typeSpinner);
    allSpinners.add(connectionSpinner);
    allSpinners.add(ipSpinner);
    allSpinners.add(mountingSpinner);
    allSpinners.add(operationModeSpinner);
    allSpinners.add(climateTypeSpinner);
    allSpinners.add(bearingTypeSpinner);
    allSpinners.add(excitationTypeSpinner);
  }

  private void setupSpinners() {
    setAdapter(typeSpinner, MOTOR_TYPES);
    setAdapter(connectionSpinner, CONNECTION_TYPES);
    setAdapter(ipSpinner, IP_TYPES);
    setAdapter(mountingSpinner, MOUNTING_TYPES);
    setAdapter(operationModeSpinner, ElectricMotor.OPERATION_MODES);
    setAdapter(climateTypeSpinner, ElectricMotor.CLIMATE_TYPES);
    setAdapter(bearingTypeSpinner, ElectricMotor.BEARING_TYPES);
    setAdapter(excitationTypeSpinner, ElectricMotor.EXCITATION_TYPES);

    String[] rpmStrings = new String[ElectricMotor.STANDARD_RPM.length];
    for (int i = 0; i < ElectricMotor.STANDARD_RPM.length; i++)
      rpmStrings[i] = String.valueOf(ElectricMotor.STANDARD_RPM[i]);
    setAdapter(rpmSpinner, rpmStrings);
  }

  private void setAdapter(Spinner s, String[] items) {
    if (s == null)
      return;
    ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
    a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    s.setAdapter(a);
  }

  private void setupListeners() {
    if (saveButton != null)
      saveButton.setOnClickListener(v -> saveMotor());
    if (deleteButton != null)
      deleteButton.setOnClickListener(v -> confirmDelete());
    if (addPhotosButton != null)
      addPhotosButton.setOnClickListener(v -> showPhotoSourceDialog());

    // ★ Переключение режимов
    if (btnEdit != null)
      btnEdit.setOnClickListener(v -> switchMode(MODE_EDIT));
    if (btnCopyAll != null)
      btnCopyAll.setOnClickListener(v -> copyAllToClipboard());

    // ★ Копирование секций
    if (sectionCopyBasic != null)
      sectionCopyBasic.setOnClickListener(v -> copySectionBasic());
    if (sectionCopyElectric != null)
      sectionCopyElectric.setOnClickListener(v -> copySectionElectric());
    if (sectionCopyMechanic != null)
      sectionCopyMechanic.setOnClickListener(v -> copySectionMechanic());
    if (sectionCopyMount != null)
      sectionCopyMount.setOnClickListener(v -> copySectionMount());

    if (mountingSpinner != null)
      mountingSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override
        public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
          updateMountingVisibility(pos);
        }

        @Override
        public void onNothingSelected(AdapterView<?> p) {
        }
      });
    if (typeSpinner != null)
      typeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override
        public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
          updateElectricalBlocks();
        }

        @Override
        public void onNothingSelected(AdapterView<?> p) {
        }
      });
  }

  // ============================================================
  // ★ Переключение режимов VIEW / EDIT
  // ============================================================

  private void switchMode(int mode) {
    currentMode = mode;
    boolean editing = mode == MODE_EDIT;

    // Поля
    for (EditText et : allInputs) {
      if (et != null) {
        et.setEnabled(editing);
        et.setFocusable(editing);
        et.setFocusableInTouchMode(editing);
      }
    }
    for (Spinner sp : allSpinners) {
      if (sp != null)
        sp.setEnabled(editing);
    }

    // Фото
    if (addPhotosButton != null)
      addPhotosButton.setVisibility(editing ? View.VISIBLE : View.GONE);

    // Нижняя панель
    if (btnEdit != null)
      btnEdit.setVisibility(editing ? View.GONE : View.VISIBLE);
    if (btnCopyAll != null)
      btnCopyAll.setVisibility(editing ? View.GONE : View.VISIBLE);
    if (saveButton != null)
      saveButton.setVisibility(editing ? View.VISIBLE : View.GONE);
    if (deleteButton != null)
      deleteButton.setVisibility((editing && !isNewMotor) ? View.VISIBLE : View.GONE);

    // Кнопки копирования секций — видны только в режиме просмотра
    int secVis = editing ? View.GONE : View.VISIBLE;
    if (sectionCopyBasic != null)
      sectionCopyBasic.setVisibility(secVis);
    if (sectionCopyElectric != null)
      sectionCopyElectric.setVisibility(secVis);
    if (sectionCopyMechanic != null)
      sectionCopyMechanic.setVisibility(secVis);
    if (sectionCopyMount != null)
      sectionCopyMount.setVisibility(secVis);

    // Заголовок
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle(editing
          ? (isNewMotor ? "⚡ Новый двигатель" : "✏️ Редактирование")
          : "⚡ " + (motor != null && motor.getBrand() != null ? motor.getBrand() : "Двигатель"));
    }
  }

  // ============================================================
  // Загрузка / UI
  // ============================================================

  private void loadMotor(String id) {
    motor = storageManager.getMotorById(id);
    if (motor != null) {
      photoPaths.clear();
      if (motor.getPhotoPaths() != null)
        photoPaths.addAll(motor.getPhotoPaths());
    } else {
      toast("Двигатель не найден");
      finish();
    }
  }

  private void updateUI() {
    if (motor == null)
      return;
    setText(brandInput, motor.getBrand());
    setText(powerInput, motor.getPower() > 0 ? df.format(motor.getPower()) : "");
    selectSpinner(rpmSpinner, ElectricMotor.STANDARD_RPM, motor.getRpm());
    selectSpinnerStr(typeSpinner, MOTOR_TYPES, motor.getMotorType());
    setText(efficiencyInput, motor.getEfficiency() > 0 ? df.format(motor.getEfficiency()) : "");
    setText(powerFactorInput, motor.getPowerFactor() > 0 ? df.format(motor.getPowerFactor()) : "");
    selectSpinnerStr(connectionSpinner, CONNECTION_TYPES, motor.getConnectionType());
    setText(currentStarInput, motor.getCurrentStar() > 0 ? df.format(motor.getCurrentStar()) : "");
    setText(voltageStarInput, motor.getVoltageStar() > 0 ? df.format(motor.getVoltageStar()) : "");
    setText(currentDeltaInput,
        motor.getCurrentDelta() > 0 ? df.format(motor.getCurrentDelta()) : "");
    setText(voltageDeltaInput,
        motor.getVoltageDelta() > 0 ? df.format(motor.getVoltageDelta()) : "");
    selectSpinnerStr(ipSpinner, IP_TYPES, motor.getIpRating());
    setText(weightInput, motor.getWeight() > 0 ? df.format(motor.getWeight()) : "");
    selectSpinnerStr(mountingSpinner, MOUNTING_TYPES, motor.getMountingType());
    setText(bearingFrontInput, motor.getBearingFront());
    setText(bearingRearInput, motor.getBearingRear());
    setText(shaftDiameterInput,
        motor.getShaftDiameter() > 0 ? df.format(motor.getShaftDiameter()) : "");
    setText(shaftLengthInput, motor.getShaftLength() > 0 ? df.format(motor.getShaftLength()) : "");
    setText(mountingHoleDistanceInput,
        motor.getMountingHoleDistance() > 0 ? df.format(motor.getMountingHoleDistance()) : "");
    setText(mountingHoleWidthInput,
        motor.getMountingHoleWidth() > 0 ? df.format(motor.getMountingHoleWidth()) : "");
    setText(mountingHoleLengthInput,
        motor.getMountingHoleLength() > 0 ? df.format(motor.getMountingHoleLength()) : "");
    setText(flangeDiameterInput,
        motor.getFlangeDiameter() > 0 ? df.format(motor.getFlangeDiameter()) : "");
    setText(centerHeightInput,
        motor.getCenterHeight() > 0 ? df.format(motor.getCenterHeight()) : "");
    selectSpinnerStr(operationModeSpinner, ElectricMotor.OPERATION_MODES, motor.getOperationMode());
    selectSpinnerStr(climateTypeSpinner, ElectricMotor.CLIMATE_TYPES, motor.getClimateType());
    selectSpinnerStr(bearingTypeSpinner, ElectricMotor.BEARING_TYPES, motor.getBearingType());
    setText(mountingHoleDiameterInput,
        motor.getMountingHoleDiameter() > 0 ? df.format(motor.getMountingHoleDiameter()) : "");
    setText(keywayWidthInput, motor.getKeywayWidth() > 0 ? df.format(motor.getKeywayWidth()) : "");
    setText(keywayDepthInput, motor.getKeywayDepth() > 0 ? df.format(motor.getKeywayDepth()) : "");
    setText(rotorCurrentInput,
        motor.getRotorCurrent() > 0 ? df.format(motor.getRotorCurrent()) : "");
    setText(rotorVoltageInput,
        motor.getRotorVoltage() > 0 ? df.format(motor.getRotorVoltage()) : "");
    selectSpinnerStr(excitationTypeSpinner, ElectricMotor.EXCITATION_TYPES,
        motor.getExcitationType());
    setText(armatureCurrentInput,
        motor.getArmatureCurrent() > 0 ? df.format(motor.getArmatureCurrent()) : "");
    setText(excitationCurrentInput,
        motor.getExcitationCurrent() > 0 ? df.format(motor.getExcitationCurrent()) : "");
    setText(armatureVoltageInput,
        motor.getArmatureVoltage() > 0 ? df.format(motor.getArmatureVoltage()) : "");
    setText(excitationVoltageInput,
        motor.getExcitationVoltage() > 0 ? df.format(motor.getExcitationVoltage()) : "");

    updatePhotoUI();
    if (mountingSpinner != null)
      updateMountingVisibility(mountingSpinner.getSelectedItemPosition());
    updateElectricalBlocks();
  }

  private void updateElectricalBlocks() {
    String t = getSpinnerStr(typeSpinner);
    boolean sync = t.contains("Синхронный"), dc = t.equals("Двигатель постоянного тока");
    setVis(findViewById(R.id.connectionBlock), sync || (!sync && !dc));
    setVis(findViewById(R.id.syncBlock), sync);
    setVis(findViewById(R.id.dcBlock), dc);
    setVis(findViewById(R.id.powerFactorBlock), !dc);
  }

  private void updateMountingVisibility(int pos) {
    if (pos < 0 || pos >= MOUNTING_TYPES.length)
      return;
    String m = MOUNTING_TYPES[pos];
    setVis(findViewById(R.id.editorFeetGroup),
        m.contains("лапах") || m.contains("комбинированный"));
    setVis(findViewById(R.id.editorFlangeGroup),
        m.contains("фланце") || m.contains("комбинированный"));
  }

  private void setVis(View v, boolean visible) {
    if (v != null)
      v.setVisibility(visible ? View.VISIBLE : View.GONE);
  }

  // ============================================================
  // ★ Копирование
  // ============================================================

  private void copyToClipboard(String label, String text) {
    if (text == null || text.isEmpty()) {
      toast(label + ": пусто");
      return;
    }
    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
    if (cm != null) {
      cm.setPrimaryClip(ClipData.newPlainText(label, text));
      toast("📋 " + label + " скопировано");
    }
  }

  private String val(EditText et) {
    String s = getText(et);
    return s.isEmpty() ? "—" : s;
  }

  private String sval(Spinner sp) {
    String s = getSpinnerStr(sp);
    return (s == null || s.isEmpty()) ? "—" : s;
  }

  private void copySectionBasic() {
    StringBuilder sb = new StringBuilder("📋 Основные параметры\n");
    sb.append("Марка: ").append(val(brandInput)).append("\n");
    sb.append("Мощность: ").append(val(powerInput)).append(" кВт\n");
    sb.append("Обороты: ").append(sval(rpmSpinner)).append(" об/мин\n");
    sb.append("Тип: ").append(sval(typeSpinner)).append("\n");
    sb.append("Режим работы: ").append(sval(operationModeSpinner)).append("\n");
    sb.append("Климат: ").append(sval(climateTypeSpinner));
    copyToClipboard("Основные параметры", sb.toString());
  }

  private void copySectionElectric() {
    StringBuilder sb = new StringBuilder("⚡ Электрические параметры\n");
    sb.append("КПД: ").append(val(efficiencyInput)).append(" %\n");
    sb.append("cos φ: ").append(val(powerFactorInput)).append("\n");
    sb.append("Подключение: ").append(sval(connectionSpinner)).append("\n");
    sb.append("Ток звезда: ").append(val(currentStarInput)).append(" А\n");
    sb.append("Напряжение звезда: ").append(val(voltageStarInput)).append(" В\n");
    sb.append("Ток треугольник: ").append(val(currentDeltaInput)).append(" А\n");
    sb.append("Напряжение треугольник: ").append(val(voltageDeltaInput)).append(" В");
    String t = getSpinnerStr(typeSpinner);
    if (t.contains("Синхронный")) {
      sb.append("\nТок ротора: ").append(val(rotorCurrentInput)).append(" А");
      sb.append("\nНапряжение ротора: ").append(val(rotorVoltageInput)).append(" В");
    }
    if (t.equals("Двигатель постоянного тока")) {
      sb.append("\nВозбуждение: ").append(sval(excitationTypeSpinner));
      sb.append("\nТок якоря: ").append(val(armatureCurrentInput)).append(" А");
      sb.append("\nТок возбуждения: ").append(val(excitationCurrentInput)).append(" А");
      sb.append("\nНапряжение якоря: ").append(val(armatureVoltageInput)).append(" В");
      sb.append("\nНапряжение возбуждения: ").append(val(excitationVoltageInput)).append(" В");
    }
    copyToClipboard("Электрические параметры", sb.toString());
  }

  private void copySectionMechanic() {
    StringBuilder sb = new StringBuilder("🔧 Механические параметры\n");
    sb.append("IP: ").append(sval(ipSpinner)).append("\n");
    sb.append("Масса: ").append(val(weightInput)).append(" кг\n");
    sb.append("Подшипник: ").append(sval(bearingTypeSpinner)).append("\n");
    sb.append("Монтаж: ").append(sval(mountingSpinner)).append("\n");
    sb.append("Подшипник перед: ").append(val(bearingFrontInput)).append("\n");
    sb.append("Подшипник зад: ").append(val(bearingRearInput)).append("\n");
    sb.append("Вал Ø: ").append(val(shaftDiameterInput)).append(" мм\n");
    sb.append("Вал L: ").append(val(shaftLengthInput)).append(" мм\n");
    sb.append("Шпонка ширина: ").append(val(keywayWidthInput)).append(" мм\n");
    sb.append("Шпонка глубина: ").append(val(keywayDepthInput)).append(" мм\n");
    sb.append("Отверстия Ø: ").append(val(mountingHoleDiameterInput)).append(" мм");
    copyToClipboard("Механические параметры", sb.toString());
  }

  private void copySectionMount() {
    StringBuilder sb = new StringBuilder("📏 Монтажные размеры\n");
    sb.append("Расст. крышка-отв.: ").append(val(mountingHoleDistanceInput)).append(" мм\n");
    sb.append("Ширина между отв.: ").append(val(mountingHoleWidthInput)).append(" мм\n");
    sb.append("Длина между отв.: ").append(val(mountingHoleLengthInput)).append(" мм\n");
    sb.append("Высота центра: ").append(val(centerHeightInput)).append(" мм\n");
    sb.append("Фланец Ø: ").append(val(flangeDiameterInput)).append(" мм");
    copyToClipboard("Монтажные размеры", sb.toString());
  }

  private void copyAllToClipboard() {
    StringBuilder sb = new StringBuilder();
    sb.append("⚡ ").append(val(brandInput)).append("\n\n");
    // Собираем текст всех секций без заголовков-эмодзи дублированием
    copySectionBasic(); // копирует в буфер последовательно — нет, нужен единый текст
    // Сформируем единый текст
    sb.setLength(0);
    sb.append("⚡ ").append(val(brandInput)).append("\n\n");
    sb.append("📋 Основные параметры\n");
    sb.append("Марка: ").append(val(brandInput)).append("\n");
    sb.append("Мощность: ").append(val(powerInput)).append(" кВт\n");
    sb.append("Обороты: ").append(sval(rpmSpinner)).append(" об/мин\n");
    sb.append("Тип: ").append(sval(typeSpinner)).append("\n");
    sb.append("Режим: ").append(sval(operationModeSpinner)).append("\n");
    sb.append("Климат: ").append(sval(climateTypeSpinner)).append("\n\n");
    sb.append("⚡ Электрические\n");
    sb.append("КПД: ").append(val(efficiencyInput)).append(" % | cos φ: ")
        .append(val(powerFactorInput)).append("\n");
    sb.append("Подключение: ").append(sval(connectionSpinner)).append("\n");
    sb.append("★: ").append(val(currentStarInput)).append(" А / ").append(val(voltageStarInput))
        .append(" В\n");
    sb.append("△: ").append(val(currentDeltaInput)).append(" А / ").append(val(voltageDeltaInput))
        .append(" В\n");
    String t = getSpinnerStr(typeSpinner);
    if (t.contains("Синхронный"))
      sb.append("Ротор: ").append(val(rotorCurrentInput)).append(" А / ")
          .append(val(rotorVoltageInput)).append(" В\n");
    if (t.equals("Двигатель постоянного тока"))
      sb.append("Якорь: ").append(val(armatureCurrentInput)).append(" А / ")
          .append(val(armatureVoltageInput)).append(" В\n").append("Возб.: ")
          .append(val(excitationCurrentInput)).append(" А / ").append(val(excitationVoltageInput))
          .append(" В (").append(sval(excitationTypeSpinner)).append(")\n");
    sb.append("\n🔧 Механические\n");
    sb.append("IP: ").append(sval(ipSpinner)).append(" | Масса: ").append(val(weightInput))
        .append(" кг\n");
    sb.append("Подшипник: ").append(sval(bearingTypeSpinner)).append(" | Монтаж: ")
        .append(sval(mountingSpinner)).append("\n");
    sb.append("Перед: ").append(val(bearingFrontInput)).append(" | Зад: ")
        .append(val(bearingRearInput)).append("\n");
    sb.append("Вал: Ø").append(val(shaftDiameterInput)).append(" × L").append(val(shaftLengthInput))
        .append(" мм\n");
    sb.append("Шпонка: ").append(val(keywayWidthInput)).append("×").append(val(keywayDepthInput))
        .append(" мм\n");
    sb.append("Отверстия Ø: ").append(val(mountingHoleDiameterInput)).append(" мм\n\n");
    sb.append("📏 Монтажные\n");
    sb.append("Крышка-отв.: ").append(val(mountingHoleDistanceInput)).append(" мм\n");
    sb.append("Ш×Д между отв.: ").append(val(mountingHoleWidthInput)).append("×")
        .append(val(mountingHoleLengthInput)).append(" мм\n");
    sb.append("Центр: ").append(val(centerHeightInput)).append(" мм | Фланец Ø: ")
        .append(val(flangeDiameterInput)).append(" мм");

    copyToClipboard("Карточка двигателя", sb.toString());
  }

  // ============================================================
  // Сохранение / удаление
  // ============================================================

  private void saveMotor() {
    String brand = getText(brandInput);
    if (brand.isEmpty()) {
      toast("Введите марку");
      brandInput.requestFocus();
      return;
    }
    double power = parseDouble(getText(powerInput));
    if (power <= 0) {
      toast("Введите мощность");
      powerInput.requestFocus();
      return;
    }
    int rpm = 0;
    if (rpmSpinner != null && rpmSpinner.getSelectedItem() != null)
      try {
        rpm = Integer.parseInt(rpmSpinner.getSelectedItem().toString());
      } catch (Exception ignored) {
      }
    if (rpm <= 0) {
      toast("Выберите обороты");
      return;
    }

    motor.setBrand(brand);
    motor.setPower(power);
    motor.setRpm(rpm);
    motor.setMotorType(getSpinnerStr(typeSpinner));
    motor.setEfficiency(parseDouble(getText(efficiencyInput)));
    motor.setPowerFactor(parseDouble(getText(powerFactorInput)));
    motor.setConnectionType(getSpinnerStr(connectionSpinner));
    motor.setCurrentStar(parseDouble(getText(currentStarInput)));
    motor.setVoltageStar(parseDouble(getText(voltageStarInput)));
    motor.setCurrentDelta(parseDouble(getText(currentDeltaInput)));
    motor.setVoltageDelta(parseDouble(getText(voltageDeltaInput)));
    motor.setIpRating(getSpinnerStr(ipSpinner));
    motor.setWeight(parseDouble(getText(weightInput)));
    motor.setMountingType(getSpinnerStr(mountingSpinner));
    motor.setBearingFront(getText(bearingFrontInput));
    motor.setBearingRear(getText(bearingRearInput));
    motor.setShaftDiameter(parseDouble(getText(shaftDiameterInput)));
    motor.setShaftLength(parseDouble(getText(shaftLengthInput)));
    motor.setMountingHoleDistance(parseDouble(getText(mountingHoleDistanceInput)));
    motor.setMountingHoleWidth(parseDouble(getText(mountingHoleWidthInput)));
    motor.setMountingHoleLength(parseDouble(getText(mountingHoleLengthInput)));
    motor.setFlangeDiameter(parseDouble(getText(flangeDiameterInput)));
    motor.setCenterHeight(parseDouble(getText(centerHeightInput)));
    motor.setOperationMode(getSpinnerStr(operationModeSpinner));
    motor.setClimateType(getSpinnerStr(climateTypeSpinner));
    motor.setBearingType(getSpinnerStr(bearingTypeSpinner));
    motor.setMountingHoleDiameter(parseDouble(getText(mountingHoleDiameterInput)));
    motor.setKeywayWidth(parseDouble(getText(keywayWidthInput)));
    motor.setKeywayDepth(parseDouble(getText(keywayDepthInput)));
    motor.setRotorCurrent(parseDouble(getText(rotorCurrentInput)));
    motor.setRotorVoltage(parseDouble(getText(rotorVoltageInput)));
    motor.setExcitationType(getSpinnerStr(excitationTypeSpinner));
    motor.setArmatureCurrent(parseDouble(getText(armatureCurrentInput)));
    motor.setExcitationCurrent(parseDouble(getText(excitationCurrentInput)));
    motor.setArmatureVoltage(parseDouble(getText(armatureVoltageInput)));
    motor.setExcitationVoltage(parseDouble(getText(excitationVoltageInput)));

    if (storageManager.saveMotor(motor)) {
      toast("✅ Сохранено");
      switchMode(MODE_VIEW);
      updateUI();
    } else
      toast("❌ Ошибка сохранения");
  }

  private void confirmDelete() {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить \"" + motor.getBrand() + "\"?")
        .setPositiveButton("Удалить", (d, w) -> {
          if (storageManager.deleteMotor(motor.getId())) {
            toast("✅ Удалено");
            finish();
          } else
            toast("❌ Ошибка");
        }).setNegativeButton("Отмена", null).show();
  }

  // ============================================================
  // ★ Фото — мультивыбор
  // ============================================================

  private void updatePhotoUI() {
    if (photoAdapter != null)
      photoAdapter.updatePhotos(photoPaths);
    if (photosContainer != null)
      photosContainer.setVisibility(photoPaths.isEmpty() ? View.GONE : View.VISIBLE);
    if (addPhotosButton != null) {
      addPhotosButton.setText(photoPaths.size() >= MAX_PHOTOS ? "📸 Максимум (" + MAX_PHOTOS + ")"
          : "📸 Добавить фото (" + photoPaths.size() + "/" + MAX_PHOTOS + ")");
      addPhotosButton.setEnabled(photoPaths.size() < MAX_PHOTOS);
    }
  }

  private void showPhotoSourceDialog() {
    if (photoPaths.size() >= MAX_PHOTOS) {
      toast("Максимум " + MAX_PHOTOS);
      return;
    }
    new AlertDialog.Builder(this).setTitle("Источник фото")
        .setItems(new String[] { "📸 Камера", "📁 Галерея (несколько)", "📂 Файловый менеджер" },
            (d, w) -> {
              switch (w) {
                case 0:
                  checkCameraAndOpen();
                  break;
                case 1:
                  openGalleryMulti();
                  break;
                case 2:
                  openFileManagerForPhotos();
                  break;
              }
            })
        .setNegativeButton("Отмена", null).show();
  }

  private void checkCameraAndOpen() {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] { Manifest.permission.CAMERA }, REQ_CAMERA);
    } else
      openCamera();
  }

  private void openCamera() {
    try {
      Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
      if (i.resolveActivity(getPackageManager()) != null) {
        File f = createImageFile();
        if (f != null) {
          currentPhotoPath = f.getAbsolutePath();
          i.putExtra(MediaStore.EXTRA_OUTPUT,
              FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f));
          startActivityForResult(i, REQ_CAMERA);
        }
      } else
        toast("Камера недоступна");
    } catch (Exception e) {
      toast("Ошибка камеры: " + e.getMessage());
    }
  }

  /** ★ Галерея с EXTRA_ALLOW_MULTIPLE — выбор нескольких фото */
  private void openGalleryMulti() {
    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
    i.setType("image/*");
    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    startActivityForResult(Intent.createChooser(i, "Выберите фото"), REQ_GALLERY);
  }

  /** ★ FileManagerActivity pick-mode — может вернуть несколько путей через EXTRA_PICKED_PATHS */
  private void openFileManagerForPhotos() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS,
          new String[] { "jpg", "jpeg", "png", "webp", "bmp", "gif" });
      startActivityForResult(i, REQ_FILE_PHOTO);
    } catch (Exception e) {
      toast("Ошибка: " + e.getMessage());
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null)
      return;

    if (requestCode == REQ_CAMERA) {
      if (currentPhotoPath != null) {
        File f = new File(currentPhotoPath);
        if (f.exists())
          savePhotoFromFile(f);
      }
      return;
    }

    if (requestCode == REQ_GALLERY) {
      List<Uri> uris = new ArrayList<>();
      if (data.getData() != null) {
        uris.add(data.getData());
      } else if (data.getClipData() != null) {
        ClipData cd = data.getClipData();
        for (int i = 0; i < cd.getItemCount(); i++)
          uris.add(cd.getItemAt(i).getUri());
      }
      if (!uris.isEmpty())
        savePhotosFromUris(uris);
      return;
    }

    if (requestCode == REQ_FILE_PHOTO) {
      // ★ Мультивыбор: сначала проверяем список путей, потом одиночный
      List<String> paths = data.getStringArrayListExtra(FileManagerActivity.EXTRA_PICKED_PATHS);
      if (paths != null && !paths.isEmpty()) {
        int saved = 0;
        for (String p : paths) {
          File f = new File(p);
          if (f.exists() && f.isFile() && photoPaths.size() < MAX_PHOTOS) {
            savePhotoFromFile(f);
            saved++;
          }
        }
        if (saved > 0)
          toast("✅ Добавлено " + saved + " фото");
        return;
      }
      String single = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (single != null && !single.isEmpty())
        savePhotoFromFile(new File(single));
    }
  }

  private void savePhotoFromFile(File src) {
    if (photoPaths.size() >= MAX_PHOTOS)
      return;
    try {
      File dir = storageManager.getMotorFolder(motor.getId());
      if (!dir.exists())
        dir.mkdirs();
      File dst = new File(dir, "photo_" + System.currentTimeMillis() + ".jpg");
      try (FileInputStream in = new FileInputStream(src);
          FileOutputStream out = new FileOutputStream(dst)) {
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) != -1)
          out.write(buf, 0, r);
      }
      photoPaths.add(dst.getAbsolutePath());
      motor.setPhotoPaths(photoPaths);
      storageManager.saveMotor(motor);
      updatePhotoUI();
    } catch (Exception e) {
      log.logError("savePhoto", e);
      toast("Ошибка фото: " + e.getMessage());
    }
  }

  private void savePhotosFromUris(List<Uri> uris) {
    int remaining = MAX_PHOTOS - photoPaths.size();
    if (uris.size() > remaining)
      uris = uris.subList(0, remaining);
    File dir = storageManager.getMotorFolder(motor.getId());
    if (!dir.exists())
      dir.mkdirs();
    int saved = 0;
    for (Uri uri : uris) {
      try {
        File dst = new File(dir, "photo_" + System.currentTimeMillis() + "_" + saved + ".jpg");
        try (InputStream in = getContentResolver().openInputStream(uri);
            FileOutputStream out = new FileOutputStream(dst)) {
          byte[] buf = new byte[8192];
          int r;
          while ((r = in.read(buf)) != -1)
            out.write(buf, 0, r);
        }
        photoPaths.add(dst.getAbsolutePath());
        saved++;
      } catch (Exception e) {
        log.logError("savePhotos", e);
      }
    }
    if (saved > 0) {
      motor.setPhotoPaths(photoPaths);
      storageManager.saveMotor(motor);
      updatePhotoUI();
      toast("✅ Добавлено " + saved + " фото");
    }
  }

  private void onPhotoClick(int pos) {
    if (pos < 0 || pos >= photoPaths.size())
      return;
    ImagePreviewActivity.start(this, new ArrayList<>(photoPaths), pos);
  }

  private void onPhotoDelete(int pos) {
    if (pos < 0 || pos >= photoPaths.size())
      return;
    if (currentMode != MODE_EDIT) {
      toast("Для удаления перейдите в режим редактирования");
      return;
    }
    new AlertDialog.Builder(this).setTitle("Удалить фото?").setPositiveButton("Удалить", (d, w) -> {
      new File(photoPaths.get(pos)).delete();
      photoPaths.remove(pos);
      motor.setPhotoPaths(photoPaths);
      storageManager.saveMotor(motor);
      updatePhotoUI();
    }).setNegativeButton("Отмена", null).show();
  }

  private File createImageFile() throws IOException {
    String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
    File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
    if (dir == null || !dir.exists())
      dir = getFilesDir();
    return File.createTempFile("JPEG_" + ts + "_", ".jpg", dir);
  }

  @Override
  public void onRequestPermissionsResult(int rc, @NonNull String[] perms, @NonNull int[] results) {
    super.onRequestPermissionsResult(rc, perms, results);
    if (rc == REQ_CAMERA && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
      openCamera();
  }

  // ============================================================
  // Хелперы
  // ============================================================

  private String getText(EditText et) {
    return et != null ? et.getText().toString().trim() : "";
  }

  private void setText(EditText et, String v) {
    if (et != null)
      et.setText(v != null ? v : "");
  }

  private double parseDouble(String s) {
    if (TextUtils.isEmpty(s))
      return 0;
    try {
      return Double.parseDouble(s.replace(',', '.'));
    } catch (Exception e) {
      return 0;
    }
  }

  private String getSpinnerStr(Spinner s) {
    if (s == null)
      return "";
    Object o = s.getSelectedItem();
    return o != null ? o.toString() : "";
  }

  private void selectSpinnerStr(Spinner s, String[] items, String val) {
    if (s == null || items == null || TextUtils.isEmpty(val))
      return;
    for (int i = 0; i < items.length; i++)
      if (items[i].equals(val)) {
        s.setSelection(i);
        return;
      }
  }

  private void selectSpinner(Spinner s, int[] values, int val) {
    if (s == null || values == null)
      return;
    for (int i = 0; i < values.length; i++)
      if (values[i] == val) {
        s.setSelection(i);
        return;
      }
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  // ============================================================
  // PhotoAdapter
  // ============================================================

  private static class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.VH> {
    private List<String> photos;
    private final OnClick click;
    private final OnDelete delete;

    interface OnClick {
      void onClick(int pos);
    }

    interface OnDelete {
      void onDelete(int pos);
    }

    PhotoAdapter(List<String> p, OnClick c, OnDelete d) {
      photos = p;
      click = c;
      delete = d;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int vt) {
      return new VH(android.view.LayoutInflater.from(parent.getContext())
          .inflate(R.layout.item_motor_photo, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
      String path = photos.get(pos);
      Bitmap bmp = BitmapFactory.decodeFile(path);
      if (bmp != null)
        h.iv.setImageBitmap(bmp);
      h.iv.setOnClickListener(v -> {
        if (click != null)
          click.onClick(pos);
      });
      h.del.setOnClickListener(v -> {
        if (delete != null)
          delete.onDelete(pos);
      });
    }

    @Override
    public int getItemCount() {
      return photos != null ? photos.size() : 0;
    }

    void updatePhotos(List<String> p) {
      photos = p;
      notifyDataSetChanged();
    }

    static class VH extends RecyclerView.ViewHolder {
      ImageView iv, del;

      VH(View v) {
        super(v);
        iv = v.findViewById(R.id.photoImageView);
        del = v.findViewById(R.id.photoDeleteButton);
      }
    }
  }
}