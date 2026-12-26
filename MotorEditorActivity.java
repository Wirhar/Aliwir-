package com.example.aliwir;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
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

/**
 * Редактор электродвигателя (перенос из Barsic → Aliwir/BaseActivity).
 *
 * ★ Адаптации: - BaseActivity вместо AppCompatActivity - MealseLogger вместо ParserLogger - FileManagerActivity (pick-mode) вместо MAS_FileExplorer - FileProvider authority = getPackageName()+".fileprovider" - Цвета через @color/* токены Aliwir
 */
public class MotorEditorActivity extends BaseActivity {

  private static final String TAG = "MotorEditor";
  private static final int REQUEST_CODE_CAMERA = 6001;
  private static final int REQUEST_CODE_PICK_PHOTOS = 6002;
  private static final int REQUEST_CODE_STORAGE = 6003;
  private static final int MAX_PHOTOS = 12;
  private static final DecimalFormat df = new DecimalFormat("#.##");

  // Типы для спиннеров
  private static final String[] MOTOR_TYPES = { "Асинхронный трёхфазный", "Синхронный",
      "Двигатель постоянного тока" };
  private static final String[] CONNECTION_TYPES = { "Звезда", "Треугольник",
      "Звезда-треугольник" };
  private static final String[] IP_TYPES = { "IP20", "IP21", "IP22", "IP23", "IP43", "IP44", "IP54",
      "IP55", "IP65", "IP66" };
  private static final String[] MOUNTING_TYPES = { "На лапах (IM B3)", "На фланце (IM B5)",
      "Комбинированный (IM B35)" };

  // Views
  private EditText brandInput, powerInput, efficiencyInput, powerFactorInput;
  private EditText currentStarInput, voltageStarInput, currentDeltaInput, voltageDeltaInput;
  private EditText weightInput, bearingFrontInput, bearingRearInput;
  private EditText shaftDiameterInput, shaftLengthInput;
  private EditText mountingHoleDistanceInput, mountingHoleWidthInput, mountingHoleLengthInput;
  private EditText flangeDiameterInput, centerHeightInput;
  private Spinner rpmSpinner, typeSpinner, connectionSpinner, ipSpinner, mountingSpinner;

  // ★ Новые поля
  private Spinner operationModeSpinner, climateTypeSpinner, bearingTypeSpinner,
      excitationTypeSpinner;
  private EditText mountingHoleDiameterInput, keywayWidthInput, keywayDepthInput;
  private EditText rotorCurrentInput, rotorVoltageInput;
  private EditText armatureCurrentInput, excitationCurrentInput;
  private EditText armatureVoltageInput, excitationVoltageInput;

  private Button saveButton, deleteButton, addPhotosButton;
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

  // ============================================================
  // Lifecycle
  // ============================================================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_motor_editor);
    log = MealseLogger.get(this, TAG);
    log.log("onCreate");

    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("⚡ Редактор двигателя");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    storageManager = new MotorStorageManager(this);
    initViews();
    setupSpinners();

    motorId = getIntent().getStringExtra("motor_id");
    if (motorId != null && !motorId.isEmpty()) {
      loadMotor(motorId);
      isNewMotor = false;
    } else {
      motor = new ElectricMotor();
      isNewMotor = true;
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
    log.log("onDestroy");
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
    saveButton = findViewById(R.id.editorSaveButton);
    deleteButton = findViewById(R.id.editorDeleteButton);
    addPhotosButton = findViewById(R.id.editorAddPhotos);
    photosRecyclerView = findViewById(R.id.editorPhotosRecyclerView);
    photosContainer = findViewById(R.id.editorPhotosContainer);

    // ★ Новые поля
    operationModeSpinner = findViewById(R.id.editorOperationMode);
    climateTypeSpinner = findViewById(R.id.editorClimateType);
    bearingTypeSpinner = findViewById(R.id.editorBearingType);
    mountingHoleDiameterInput = findViewById(R.id.editorMountingHoleDiameter);
    keywayWidthInput = findViewById(R.id.editorKeywayWidth);
    keywayDepthInput = findViewById(R.id.editorKeywayDepth);
    rotorCurrentInput = findViewById(R.id.editorRotorCurrent);
    excitationTypeSpinner = findViewById(R.id.editorExcitationType);
    armatureCurrentInput = findViewById(R.id.editorArmatureCurrent);
    excitationCurrentInput = findViewById(R.id.editorExcitationCurrent);
    armatureVoltageInput = findViewById(R.id.editorArmatureVoltage);
    excitationVoltageInput = findViewById(R.id.editorExcitationVoltage);
    rotorVoltageInput = findViewById(R.id.editorRotorVoltage);

    if (photosRecyclerView != null) {
      photosRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
      photoAdapter = new PhotoAdapter(photoPaths, this::onPhotoClick, this::onPhotoDelete);
      photosRecyclerView.setAdapter(photoAdapter);
    }
  }

  private void setupSpinners() {
    ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, MOTOR_TYPES);
    typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (typeSpinner != null)
      typeSpinner.setAdapter(typeAdapter);

    ArrayAdapter<String> connAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, CONNECTION_TYPES);
    connAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (connectionSpinner != null)
      connectionSpinner.setAdapter(connAdapter);

    String[] rpmStrings = new String[ElectricMotor.STANDARD_RPM.length];
    for (int i = 0; i < ElectricMotor.STANDARD_RPM.length; i++)
      rpmStrings[i] = String.valueOf(ElectricMotor.STANDARD_RPM[i]);
    ArrayAdapter<String> rpmAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        rpmStrings);
    rpmAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (rpmSpinner != null)
      rpmSpinner.setAdapter(rpmAdapter);

    ArrayAdapter<String> ipAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        IP_TYPES);
    ipAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (ipSpinner != null)
      ipSpinner.setAdapter(ipAdapter);

    ArrayAdapter<String> mountAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, MOUNTING_TYPES);
    mountAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (mountingSpinner != null)
      mountingSpinner.setAdapter(mountAdapter);

    // ★ Новые спиннеры
    ArrayAdapter<String> opModeAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, ElectricMotor.OPERATION_MODES);
    opModeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (operationModeSpinner != null)
      operationModeSpinner.setAdapter(opModeAdapter);

    ArrayAdapter<String> climateAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, ElectricMotor.CLIMATE_TYPES);
    climateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (climateTypeSpinner != null)
      climateTypeSpinner.setAdapter(climateAdapter);

    ArrayAdapter<String> bearingAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, ElectricMotor.BEARING_TYPES);
    bearingAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (bearingTypeSpinner != null)
      bearingTypeSpinner.setAdapter(bearingAdapter);

    ArrayAdapter<String> excAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        ElectricMotor.EXCITATION_TYPES);
    excAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    if (excitationTypeSpinner != null)
      excitationTypeSpinner.setAdapter(excAdapter);
  }

  private void setupListeners() {
    if (saveButton != null)
      saveButton.setOnClickListener(v -> saveMotor());
    if (deleteButton != null)
      deleteButton.setOnClickListener(v -> confirmDelete());
    if (addPhotosButton != null)
      addPhotosButton.setOnClickListener(v -> showPhotoSourceDialog());

    if (mountingSpinner != null) {
      mountingSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override
        public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
          updateMountingFieldsVisibility(pos);
        }

        @Override
        public void onNothingSelected(AdapterView<?> p) {
        }
      });
    }

    if (typeSpinner != null) {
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
      updateUI();
      log.log("Loaded motor: " + motor.getBrand());
    } else {
      toast("Двигатель не найден");
      finish();
    }
  }

  private void updateUI() {
    if (motor == null)
      return;
    try {
      setText(brandInput, motor.getBrand());
      setText(powerInput, motor.getPower() > 0 ? df.format(motor.getPower()) : "");

      if (rpmSpinner != null) {
        String rpmStr = String.valueOf(motor.getRpm());
        for (int i = 0; i < ElectricMotor.STANDARD_RPM.length; i++) {
          if (String.valueOf(ElectricMotor.STANDARD_RPM[i]).equals(rpmStr)) {
            rpmSpinner.setSelection(i);
            break;
          }
        }
      }

      setSpinnerSelection(typeSpinner, MOTOR_TYPES, motor.getMotorType());
      setText(efficiencyInput, motor.getEfficiency() > 0 ? df.format(motor.getEfficiency()) : "");
      setText(powerFactorInput,
          motor.getPowerFactor() > 0 ? df.format(motor.getPowerFactor()) : "");
      setSpinnerSelection(connectionSpinner, CONNECTION_TYPES, motor.getConnectionType());
      setText(currentStarInput,
          motor.getCurrentStar() > 0 ? df.format(motor.getCurrentStar()) : "");
      setText(voltageStarInput,
          motor.getVoltageStar() > 0 ? df.format(motor.getVoltageStar()) : "");
      setText(currentDeltaInput,
          motor.getCurrentDelta() > 0 ? df.format(motor.getCurrentDelta()) : "");
      setText(voltageDeltaInput,
          motor.getVoltageDelta() > 0 ? df.format(motor.getVoltageDelta()) : "");
      setSpinnerSelection(ipSpinner, IP_TYPES, motor.getIpRating());
      setText(weightInput, motor.getWeight() > 0 ? df.format(motor.getWeight()) : "");
      setSpinnerSelection(mountingSpinner, MOUNTING_TYPES, motor.getMountingType());
      setText(bearingFrontInput, motor.getBearingFront());
      setText(bearingRearInput, motor.getBearingRear());
      setText(shaftDiameterInput,
          motor.getShaftDiameter() > 0 ? df.format(motor.getShaftDiameter()) : "");
      setText(shaftLengthInput,
          motor.getShaftLength() > 0 ? df.format(motor.getShaftLength()) : "");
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

      // ★ Новые поля
      setSpinnerSelection(operationModeSpinner, ElectricMotor.OPERATION_MODES,
          motor.getOperationMode());
      setSpinnerSelection(climateTypeSpinner, ElectricMotor.CLIMATE_TYPES, motor.getClimateType());
      setSpinnerSelection(bearingTypeSpinner, ElectricMotor.BEARING_TYPES, motor.getBearingType());
      setText(mountingHoleDiameterInput,
          motor.getMountingHoleDiameter() > 0 ? df.format(motor.getMountingHoleDiameter()) : "");
      setText(keywayWidthInput,
          motor.getKeywayWidth() > 0 ? df.format(motor.getKeywayWidth()) : "");
      setText(keywayDepthInput,
          motor.getKeywayDepth() > 0 ? df.format(motor.getKeywayDepth()) : "");
      setText(rotorCurrentInput,
          motor.getRotorCurrent() > 0 ? df.format(motor.getRotorCurrent()) : "");
      setText(rotorVoltageInput,
          motor.getRotorVoltage() > 0 ? df.format(motor.getRotorVoltage()) : "");
      setSpinnerSelection(excitationTypeSpinner, ElectricMotor.EXCITATION_TYPES,
          motor.getExcitationType());
      setText(armatureCurrentInput,
          motor.getArmatureCurrent() > 0 ? df.format(motor.getArmatureCurrent()) : "");
      setText(excitationCurrentInput,
          motor.getExcitationCurrent() > 0 ? df.format(motor.getExcitationCurrent()) : "");
      setText(armatureVoltageInput,
          motor.getArmatureVoltage() > 0 ? df.format(motor.getArmatureVoltage()) : "");
      setText(excitationVoltageInput,
          motor.getExcitationVoltage() > 0 ? df.format(motor.getExcitationVoltage()) : "");

      if (deleteButton != null)
        deleteButton.setVisibility(isNewMotor ? View.GONE : View.VISIBLE);
      updatePhotoUI();

      if (mountingSpinner != null)
        updateMountingFieldsVisibility(mountingSpinner.getSelectedItemPosition());
      updateElectricalBlocks();
    } catch (Exception e) {
      log.logError("updateUI", e);
    }
  }

  private void updateElectricalBlocks() {
    String motorType = getSpinnerSelection(typeSpinner);
    View connectionBlock = findViewById(R.id.connectionBlock);
    View syncBlock = findViewById(R.id.syncBlock);
    View dcBlock = findViewById(R.id.dcBlock);
    View powerFactorBlock = findViewById(R.id.powerFactorBlock);

    boolean isSync = motorType.contains("Синхронный");
    boolean isDc = motorType.equals("Двигатель постоянного тока");

    if (connectionBlock != null)
      connectionBlock.setVisibility((isSync || (!isSync && !isDc)) ? View.VISIBLE : View.GONE);
    if (syncBlock != null)
      syncBlock.setVisibility(isSync ? View.VISIBLE : View.GONE);
    if (dcBlock != null)
      dcBlock.setVisibility(isDc ? View.VISIBLE : View.GONE);
    if (powerFactorBlock != null)
      powerFactorBlock.setVisibility(!isDc ? View.VISIBLE : View.GONE);
  }

  private void updateMountingFieldsVisibility(int mountingPosition) {
    if (mountingPosition < 0 || mountingPosition >= MOUNTING_TYPES.length)
      return;
    String mounting = MOUNTING_TYPES[mountingPosition];
    boolean showFeet = mounting.contains("лапах") || mounting.contains("комбинированный");
    boolean showFlange = mounting.contains("фланце") || mounting.contains("комбинированный");
    View feetGroup = findViewById(R.id.editorFeetGroup);
    View flangeGroup = findViewById(R.id.editorFlangeGroup);
    if (feetGroup != null)
      feetGroup.setVisibility(showFeet ? View.VISIBLE : View.GONE);
    if (flangeGroup != null)
      flangeGroup.setVisibility(showFlange ? View.VISIBLE : View.GONE);
  }

  // ============================================================
  // Сохранение
  // ============================================================

  private void saveMotor() {
    String brand = getText(brandInput);
    if (brand.isEmpty()) {
      toast("Введите марку двигателя");
      brandInput.requestFocus();
      return;
    }
    double power = parseDouble(getText(powerInput));
    if (power <= 0) {
      toast("Введите мощность (кВт)");
      powerInput.requestFocus();
      return;
    }
    int rpm = 0;
    if (rpmSpinner != null && rpmSpinner.getSelectedItem() != null) {
      try {
        rpm = Integer.parseInt(rpmSpinner.getSelectedItem().toString());
      } catch (NumberFormatException ignored) {
      }
    }
    if (rpm <= 0) {
      toast("Выберите обороты");
      return;
    }

    motor.setBrand(brand);
    motor.setPower(power);
    motor.setRpm(rpm);
    motor.setMotorType(getSpinnerSelection(typeSpinner));
    motor.setEfficiency(parseDouble(getText(efficiencyInput)));
    motor.setPowerFactor(parseDouble(getText(powerFactorInput)));
    motor.setConnectionType(getSpinnerSelection(connectionSpinner));
    motor.setCurrentStar(parseDouble(getText(currentStarInput)));
    motor.setVoltageStar(parseDouble(getText(voltageStarInput)));
    motor.setCurrentDelta(parseDouble(getText(currentDeltaInput)));
    motor.setVoltageDelta(parseDouble(getText(voltageDeltaInput)));
    motor.setIpRating(getSpinnerSelection(ipSpinner));
    motor.setWeight(parseDouble(getText(weightInput)));
    motor.setMountingType(getSpinnerSelection(mountingSpinner));
    motor.setBearingFront(getText(bearingFrontInput));
    motor.setBearingRear(getText(bearingRearInput));
    motor.setShaftDiameter(parseDouble(getText(shaftDiameterInput)));
    motor.setShaftLength(parseDouble(getText(shaftLengthInput)));
    motor.setMountingHoleDistance(parseDouble(getText(mountingHoleDistanceInput)));
    motor.setMountingHoleWidth(parseDouble(getText(mountingHoleWidthInput)));
    motor.setMountingHoleLength(parseDouble(getText(mountingHoleLengthInput)));
    motor.setFlangeDiameter(parseDouble(getText(flangeDiameterInput)));
    motor.setCenterHeight(parseDouble(getText(centerHeightInput)));

    // ★ Новые поля
    motor.setOperationMode(getSpinnerSelection(operationModeSpinner));
    motor.setClimateType(getSpinnerSelection(climateTypeSpinner));
    motor.setBearingType(getSpinnerSelection(bearingTypeSpinner));
    motor.setMountingHoleDiameter(parseDouble(getText(mountingHoleDiameterInput)));
    motor.setKeywayWidth(parseDouble(getText(keywayWidthInput)));
    motor.setKeywayDepth(parseDouble(getText(keywayDepthInput)));
    motor.setRotorCurrent(parseDouble(getText(rotorCurrentInput)));
    motor.setRotorVoltage(parseDouble(getText(rotorVoltageInput)));
    motor.setExcitationType(getSpinnerSelection(excitationTypeSpinner));
    motor.setArmatureCurrent(parseDouble(getText(armatureCurrentInput)));
    motor.setExcitationCurrent(parseDouble(getText(excitationCurrentInput)));
    motor.setArmatureVoltage(parseDouble(getText(armatureVoltageInput)));
    motor.setExcitationVoltage(parseDouble(getText(excitationVoltageInput)));

    if (storageManager.saveMotor(motor)) {
      toast("✅ Двигатель сохранён");
      log.log("Motor saved: " + motor.getBrand());
      finish();
    } else {
      toast("❌ Ошибка сохранения");
    }
  }

  private void confirmDelete() {
    new AlertDialog.Builder(this).setTitle("Удаление двигателя")
        .setMessage("Удалить двигатель \"" + motor.getBrand() + "\"?")
        .setPositiveButton("Удалить", (d, w) -> {
          if (storageManager.deleteMotor(motor.getId())) {
            toast("✅ Двигатель удалён");
            finish();
          } else
            toast("❌ Ошибка удаления");
        }).setNegativeButton("Отмена", null).show();
  }

  // ============================================================
  // Фото
  // ============================================================

  private void updatePhotoUI() {
    if (photoAdapter != null)
      photoAdapter.updatePhotos(photoPaths);
    if (photosContainer != null)
      photosContainer.setVisibility(photoPaths.isEmpty() ? View.GONE : View.VISIBLE);
    if (addPhotosButton != null) {
      addPhotosButton
          .setText(photoPaths.size() >= MAX_PHOTOS ? "📸 Максимум фото (" + MAX_PHOTOS + ")"
              : "📸 Добавить фото (" + photoPaths.size() + "/" + MAX_PHOTOS + ")");
      addPhotosButton.setEnabled(photoPaths.size() < MAX_PHOTOS);
    }
  }

  private void showPhotoSourceDialog() {
    if (photoPaths.size() >= MAX_PHOTOS) {
      toast("Максимум " + MAX_PHOTOS + " фото");
      return;
    }
    new AlertDialog.Builder(this).setTitle("Выберите источник фото")
        .setItems(new String[] { "📸 Камера", "📁 Галерея", "📂 Файловый менеджер" }, (d, w) -> {
          switch (w) {
            case 0:
              checkPermissionsAndOpenCamera();
              break;
            case 1:
              openGallery();
              break;
            case 2:
              openFileManagerForPhoto();
              break;
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void checkPermissionsAndOpenCamera() {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] { Manifest.permission.CAMERA }, REQUEST_CODE_CAMERA);
      return;
    }
    openCamera();
  }

  private void openCamera() {
    try {
      Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
      if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
        File photoFile = createImageFile();
        if (photoFile != null) {
          currentPhotoPath = photoFile.getAbsolutePath();
          Uri photoUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider",
              photoFile);
          takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
          startActivityForResult(takePictureIntent, REQUEST_CODE_CAMERA);
        }
      } else {
        toast("Камера недоступна");
      }
    } catch (Exception e) {
      log.logError("openCamera", e);
      toast("Ошибка камеры: " + e.getMessage());
    }
  }

  private File createImageFile() throws IOException {
    String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
    File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
    if (storageDir == null || !storageDir.exists())
      storageDir = getFilesDir();
    return File.createTempFile("JPEG_" + ts + "_", ".jpg", storageDir);
  }

  private void openGallery() {
    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
    intent.setType("image/*");
    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    startActivityForResult(Intent.createChooser(intent, "Выберите фото"), REQUEST_CODE_PICK_PHOTOS);
  }

  /** ★ Aliwir FileManagerActivity вместо MAS_FileExplorer */
  private void openFileManagerForPhoto() {
    try {
      Intent i = new Intent(this, FileManagerActivity.class);
      i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
      i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS,
          new String[] { "jpg", "jpeg", "png", "webp", "bmp", "gif" });
      startActivityForResult(i, REQUEST_CODE_STORAGE);
    } catch (Exception e) {
      toast("Не удалось открыть менеджер: " + e.getMessage());
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == REQUEST_CODE_CAMERA && resultCode == RESULT_OK) {
      if (currentPhotoPath != null) {
        File f = new File(currentPhotoPath);
        if (f.exists())
          savePhotoFromFile(f);
      }
      return;
    }

    if (requestCode == REQUEST_CODE_PICK_PHOTOS && resultCode == RESULT_OK && data != null) {
      List<Uri> uris = new ArrayList<>();
      if (data.getData() != null)
        uris.add(data.getData());
      else if (data.getClipData() != null)
        for (int i = 0; i < data.getClipData().getItemCount(); i++)
          uris.add(data.getClipData().getItemAt(i).getUri());
      if (!uris.isEmpty())
        savePhotos(uris);
      return;
    }

    if (requestCode == REQUEST_CODE_STORAGE && resultCode == RESULT_OK && data != null) {
      String path = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
      if (path != null && !path.isEmpty()) {
        File f = new File(path);
        if (f.exists() && f.isFile())
          savePhotoFromFile(f);
        else
          toast("Файл недоступен");
      }
    }
  }

  private void savePhotoFromFile(File sourceFile) {
    if (photoPaths.size() >= MAX_PHOTOS) {
      toast("Максимум " + MAX_PHOTOS + " фото");
      return;
    }
    try {
      File motorFolder = storageManager.getMotorFolder(motor.getId());
      if (!motorFolder.exists())
        motorFolder.mkdirs();
      String fileName = "photo_" + System.currentTimeMillis() + ".jpg";
      File destFile = new File(motorFolder, fileName);
      try (FileInputStream fis = new FileInputStream(sourceFile);
          FileOutputStream fos = new FileOutputStream(destFile)) {
        byte[] buf = new byte[8192];
        int r;
        while ((r = fis.read(buf)) != -1)
          fos.write(buf, 0, r);
      }
      photoPaths.add(destFile.getAbsolutePath());
      motor.setPhotoPaths(photoPaths);
      storageManager.saveMotor(motor);
      updatePhotoUI();
      toast("✅ Фото добавлено");
      if (currentPhotoPath != null) {
        new File(currentPhotoPath).delete();
        currentPhotoPath = null;
      }
    } catch (Exception e) {
      log.logError("savePhotoFromFile", e);
      toast("Ошибка фото: " + e.getMessage());
    }
  }

  private void savePhotos(List<Uri> uris) {
    int remaining = MAX_PHOTOS - photoPaths.size();
    if (uris.size() > remaining)
      uris = uris.subList(0, remaining);
    File motorFolder = storageManager.getMotorFolder(motor.getId());
    if (!motorFolder.exists())
      motorFolder.mkdirs();
    int saved = 0;
    for (Uri uri : uris) {
      try {
        File photoFile = new File(motorFolder,
            "photo_" + System.currentTimeMillis() + "_" + saved + ".jpg");
        try (InputStream in = getContentResolver().openInputStream(uri);
            FileOutputStream out = new FileOutputStream(photoFile)) {
          byte[] buf = new byte[8192];
          int r;
          while ((r = in.read(buf)) != -1)
            out.write(buf, 0, r);
        }
        photoPaths.add(photoFile.getAbsolutePath());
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

  private void onPhotoClick(int position) {
    if (position < 0 || position >= photoPaths.size())
      return;
    ArrayList<String> paths = new ArrayList<>(photoPaths);
    ImagePreviewActivity.start(this, paths, position);
  }

  private void onPhotoDelete(int position) {
    if (position < 0 || position >= photoPaths.size())
      return;
    new AlertDialog.Builder(this).setTitle("Удаление фото").setMessage("Удалить это фото?")
        .setPositiveButton("Удалить", (d, w) -> {
          String path = photoPaths.get(position);
          new File(path).delete();
          photoPaths.remove(position);
          motor.setPhotoPaths(photoPaths);
          storageManager.saveMotor(motor);
          updatePhotoUI();
          toast("Фото удалено");
        }).setNegativeButton("Отмена", null).show();
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
      @NonNull int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQUEST_CODE_CAMERA) {
      if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED)
        openCamera();
      else
        toast("Для камеры нужно разрешение");
    }
  }

  // ============================================================
  // Хелперы
  // ============================================================

  private String getText(EditText et) {
    return et != null ? et.getText().toString().trim() : "";
  }

  private void setText(EditText et, String val) {
    if (et != null)
      et.setText(val != null ? val : "");
  }

  private void setText(EditText et, double val) {
    if (et != null)
      et.setText(val > 0 ? df.format(val) : "");
  }

  private double parseDouble(String value) {
    if (TextUtils.isEmpty(value))
      return 0;
    try {
      return Double.parseDouble(value.replace(',', '.'));
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  private String getSpinnerSelection(Spinner spinner) {
    if (spinner == null)
      return "";
    Object sel = spinner.getSelectedItem();
    return sel != null ? sel.toString() : "";
  }

  private void setSpinnerSelection(Spinner spinner, String[] items, String value) {
    if (spinner == null || items == null)
      return;
    if (TextUtils.isEmpty(value)) {
      spinner.setSelection(0);
      return;
    }
    for (int i = 0; i < items.length; i++) {
      if (items[i].equals(value)) {
        spinner.setSelection(i);
        return;
      }
    }
    spinner.setSelection(0);
  }

  private void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  // ============================================================
  // PhotoAdapter
  // ============================================================

  private static class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.PhotoViewHolder> {
    private List<String> photos;
    private final OnPhotoClickListener clickListener;
    private final OnPhotoDeleteListener deleteListener;

    interface OnPhotoClickListener {
      void onPhotoClick(int position);
    }

    interface OnPhotoDeleteListener {
      void onPhotoDelete(int position);
    }

    PhotoAdapter(List<String> photos, OnPhotoClickListener cl, OnPhotoDeleteListener dl) {
      this.photos = photos;
      this.clickListener = cl;
      this.deleteListener = dl;
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
      View v = android.view.LayoutInflater.from(parent.getContext())
          .inflate(R.layout.item_motor_photo, parent, false);
      return new PhotoViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
      String path = photos.get(position);
      File file = new File(path);
      if (file.exists()) {
        Bitmap bmp = BitmapFactory.decodeFile(path);
        if (bmp != null)
          holder.imageView.setImageBitmap(bmp);
      }
      holder.imageView.setOnClickListener(v -> {
        if (clickListener != null)
          clickListener.onPhotoClick(position);
      });
      holder.deleteButton.setOnClickListener(v -> {
        if (deleteListener != null)
          deleteListener.onPhotoDelete(position);
      });
    }

    @Override
    public int getItemCount() {
      return photos != null ? photos.size() : 0;
    }

    void updatePhotos(List<String> newPhotos) {
      this.photos = newPhotos;
      notifyDataSetChanged();
    }

    static class PhotoViewHolder extends RecyclerView.ViewHolder {
      ImageView imageView, deleteButton;

      PhotoViewHolder(@NonNull View v) {
        super(v);
        imageView = v.findViewById(R.id.photoImageView);
        deleteButton = v.findViewById(R.id.photoDeleteButton);
      }
    }
  }
}