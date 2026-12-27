package com.example.aliwir;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TechUnitEditorActivity extends BaseActivity {

  private static final int MODE_VIEW = 0, MODE_EDIT = 1;
  private static final int REQ_GALLERY = 6101, REQ_FILE_PHOTO = 6102;
  private static final int MAX_PHOTOS = 20;
  private static final DecimalFormat df = new DecimalFormat("#.##");
  private static final String[] OPERATION_MODES = { "Реверсивный", "Не реверсивный" };
  private static final String[] REPAIR_TYPES = { "ТО - техническое обслуживание",
      "ТР - текущий ремонт", "СР - средний ремонт", "КР - капитальный ремонт", "Диагностика",
      "Замена подшипников", "Замена обмотки", "Профилактика" };

  private int currentMode = MODE_EDIT;
  private TechUnitStorageManager storageManager;
  private MotorStorageManager motorStorageManager;
  private MealseLogger log;
  private TechUnit unit;
  private String unitId;
  private boolean isNew;

  // Поля
  private EditText nameInput, locationInput, connectionPointInput, notesInput, innerDiameterInput;
  private Spinner operationModeSpinner, transmissionTypeSpinner, couplingTypeSpinner,
      pulleyTypeSpinner, reducerConnectionTypeSpinner;
  private EditText couplingOuterDiameterInput, couplingLengthInput, couplingBoltCountInput,
      couplingBoltDiameterInput;
  private EditText pulleyOuterDiameterInput, pulleyWidthInput, pulleyGroovesInput,
      pulleyGrooveAngleInput;
  private EditText reducerOutputShaftDiameterInput, reducerMountingDistanceInput,
      reducerMountingTypeInput;
  private View couplingBlock, pulleyBlock, reducerBlock;
  private LinearLayout motorsContainer, repairsContainer;
  private Button addMotorButton, addRepairButton, addSchemeButton, addControlPanelButton,
      addPhotoButton;
  private Button btnEdit, btnCopyAll, saveButton, deleteButton;
  private ImageButton sectionCopyInfo, sectionCopyTransmission, sectionCopyMotors,
      sectionCopyRepairs, sectionCopyNotes;
  private RecyclerView schemeRecyclerView, controlPanelRecyclerView, photoRecyclerView;

  // ★ Визуализация
  private ProgressBar completionProgress;
  private TextView completionText;
  private View schemeContainer, controlPanelContainer, photoContainer;

  private final List<TechUnit.MotorAssignment> assignments = new ArrayList<>();
  private final List<TechUnit.RepairRecord> repairs = new ArrayList<>();
  private final List<String> schemePaths = new ArrayList<>();
  private final List<String> panelPaths = new ArrayList<>();
  private final List<String> photoPaths = new ArrayList<>();
  private PhotoAdapter schemeAdapter, panelAdapter, photoAdapter;

  private List<EditText> allInputs;
  private List<Spinner> allSpinners;
  private int pendingPhotoTarget = 0;

  // ==================== Lifecycle ====================

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_tech_unit_editor);
    log = MealseLogger.get(this, "TechUnitEditor");

    android.widget.Toolbar toolbar = findViewById(R.id.tech_editor_toolbar);
    setSupportActionBar(toolbar);
    if (getSupportActionBar() != null)
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);

    storageManager = new TechUnitStorageManager(this);
    motorStorageManager = new MotorStorageManager(this);
    initViews();
    collectFields();
    setupSpinners();

    unitId = getIntent().getStringExtra("tech_unit_id");
    if (unitId != null && !unitId.isEmpty()) {
      unit = storageManager.getTechUnitById(unitId);
      if (unit == null) {
        toast("Единица не найдена");
        finish();
        return;
      }
      isNew = false;
      loadLists();
      switchMode(MODE_VIEW);
    } else {
      unit = new TechUnit();
      isNew = true;
      switchMode(MODE_EDIT);
    }
    setupListeners();
    attachWatchers();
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
    if (motorStorageManager != null)
      motorStorageManager.close();
  }

  // ==================== Init ====================

  private void initViews() {
    nameInput = findViewById(R.id.nameInput);
    locationInput = findViewById(R.id.locationInput);
    connectionPointInput = findViewById(R.id.connectionPointInput);
    notesInput = findViewById(R.id.notesInput);
    innerDiameterInput = findViewById(R.id.innerDiameterInput);
    operationModeSpinner = findViewById(R.id.operationModeSpinner);
    transmissionTypeSpinner = findViewById(R.id.transmissionTypeSpinner);
    couplingTypeSpinner = findViewById(R.id.couplingTypeSpinner);
    pulleyTypeSpinner = findViewById(R.id.pulleyTypeSpinner);
    reducerConnectionTypeSpinner = findViewById(R.id.reducerConnectionTypeSpinner);
    couplingOuterDiameterInput = findViewById(R.id.couplingOuterDiameterInput);
    couplingLengthInput = findViewById(R.id.couplingLengthInput);
    couplingBoltCountInput = findViewById(R.id.couplingBoltCountInput);
    couplingBoltDiameterInput = findViewById(R.id.couplingBoltDiameterInput);
    pulleyOuterDiameterInput = findViewById(R.id.pulleyOuterDiameterInput);
    pulleyWidthInput = findViewById(R.id.pulleyWidthInput);
    pulleyGroovesInput = findViewById(R.id.pulleyGroovesInput);
    pulleyGrooveAngleInput = findViewById(R.id.pulleyGrooveAngleInput);
    reducerOutputShaftDiameterInput = findViewById(R.id.reducerOutputShaftDiameterInput);
    reducerMountingDistanceInput = findViewById(R.id.reducerMountingDistanceInput);
    reducerMountingTypeInput = findViewById(R.id.reducerMountingTypeInput);
    couplingBlock = findViewById(R.id.couplingBlock);
    pulleyBlock = findViewById(R.id.pulleyBlock);
    reducerBlock = findViewById(R.id.reducerBlock);
    motorsContainer = findViewById(R.id.motorsContainer);
    repairsContainer = findViewById(R.id.repairsContainer);
    addMotorButton = findViewById(R.id.addMotorButton);
    addRepairButton = findViewById(R.id.addRepairButton);
    addSchemeButton = findViewById(R.id.addSchemeButton);
    addControlPanelButton = findViewById(R.id.addControlPanelButton);
    addPhotoButton = findViewById(R.id.addPhotoButton);
    btnEdit = findViewById(R.id.btnEdit);
    btnCopyAll = findViewById(R.id.btnCopyAll);
    saveButton = findViewById(R.id.editorSaveButton);
    deleteButton = findViewById(R.id.editorDeleteButton);
    sectionCopyInfo = findViewById(R.id.sectionCopyInfo);
    sectionCopyTransmission = findViewById(R.id.sectionCopyTransmission);
    sectionCopyMotors = findViewById(R.id.sectionCopyMotors);
    sectionCopyRepairs = findViewById(R.id.sectionCopyRepairs);
    sectionCopyNotes = findViewById(R.id.sectionCopyNotes);
    schemeRecyclerView = findViewById(R.id.schemeRecyclerView);
    controlPanelRecyclerView = findViewById(R.id.controlPanelRecyclerView);
    photoRecyclerView = findViewById(R.id.photoRecyclerView);
    completionProgress = findViewById(R.id.completionProgress);
    completionText = findViewById(R.id.completionText);
    schemeContainer = findViewById(R.id.schemeContainer);
    controlPanelContainer = findViewById(R.id.controlPanelContainer);
    photoContainer = findViewById(R.id.photoContainer);

    schemeRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
    controlPanelRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
    photoRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
    schemeAdapter = new PhotoAdapter(schemePaths, p -> openPhotos(schemePaths, p),
        p -> deletePhoto(schemePaths, p, schemeAdapter));
    panelAdapter = new PhotoAdapter(panelPaths, p -> openPhotos(panelPaths, p),
        p -> deletePhoto(panelPaths, p, panelAdapter));
    photoAdapter = new PhotoAdapter(photoPaths, p -> openPhotos(photoPaths, p),
        p -> deletePhoto(photoPaths, p, photoAdapter));
    schemeRecyclerView.setAdapter(schemeAdapter);
    controlPanelRecyclerView.setAdapter(panelAdapter);
    photoRecyclerView.setAdapter(photoAdapter);
  }

  private void collectFields() {
    allInputs = new ArrayList<>();
    allInputs.add(nameInput);
    allInputs.add(locationInput);
    allInputs.add(connectionPointInput);
    allInputs.add(notesInput);
    allInputs.add(innerDiameterInput);
    allInputs.add(couplingOuterDiameterInput);
    allInputs.add(couplingLengthInput);
    allInputs.add(couplingBoltCountInput);
    allInputs.add(couplingBoltDiameterInput);
    allInputs.add(pulleyOuterDiameterInput);
    allInputs.add(pulleyWidthInput);
    allInputs.add(pulleyGroovesInput);
    allInputs.add(pulleyGrooveAngleInput);
    allInputs.add(reducerOutputShaftDiameterInput);
    allInputs.add(reducerMountingDistanceInput);
    allInputs.add(reducerMountingTypeInput);
    allSpinners = new ArrayList<>();
    allSpinners.add(operationModeSpinner);
    allSpinners.add(transmissionTypeSpinner);
    allSpinners.add(couplingTypeSpinner);
    allSpinners.add(pulleyTypeSpinner);
    allSpinners.add(reducerConnectionTypeSpinner);
  }

  private void setupSpinners() {
    setAdapter(operationModeSpinner, OPERATION_MODES);
    setAdapter(transmissionTypeSpinner, TechUnit.TRANSMISSION_TYPES);
    setAdapter(couplingTypeSpinner, TechUnit.COUPLING_TYPES);
    setAdapter(pulleyTypeSpinner, TechUnit.PULLEY_TYPES);
    setAdapter(reducerConnectionTypeSpinner, TechUnit.REDUCER_CONNECTION_TYPES);
  }

  private void setAdapter(Spinner s, String[] items) {
    ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
    a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    s.setAdapter(a);
  }

  private void setupListeners() {
    saveButton.setOnClickListener(v -> save());
    deleteButton.setOnClickListener(v -> confirmDelete());
    btnEdit.setOnClickListener(v -> switchMode(MODE_EDIT));
    btnCopyAll.setOnClickListener(v -> copyAll());
    addMotorButton.setOnClickListener(v -> selectMotor());
    addRepairButton.setOnClickListener(v -> showAddRepairDialog());
    addSchemeButton.setOnClickListener(v -> pickPhotos(0));
    addControlPanelButton.setOnClickListener(v -> pickPhotos(1));
    addPhotoButton.setOnClickListener(v -> pickPhotos(2));
    sectionCopyInfo.setOnClickListener(v -> copyInfo());
    sectionCopyTransmission.setOnClickListener(v -> copyTransmission());
    sectionCopyMotors.setOnClickListener(v -> copyMotors());
    sectionCopyRepairs.setOnClickListener(v -> copyRepairs());
    sectionCopyNotes.setOnClickListener(v -> copyToClipboard("Заметки", val(notesInput)));
    transmissionTypeSpinner
        .setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
            updateTransmissionBlocks();
          }

          @Override
          public void onNothingSelected(android.widget.AdapterView<?> p) {
          }
        });
  }

  private void attachWatchers() {
    android.text.TextWatcher w = new android.text.TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void onTextChanged(CharSequence s, int a, int b, int c) {
      }

      @Override
      public void afterTextChanged(android.text.Editable s) {
        updateCompletion();
      }
    };
    for (EditText et : allInputs)
      if (et != null)
        et.addTextChangedListener(w);
  }

  // ==================== Режимы ====================

  private void switchMode(int mode) {
    currentMode = mode;
    boolean edit = mode == MODE_EDIT;
    for (EditText et : allInputs)
      if (et != null) {
        et.setEnabled(edit);
        et.setFocusable(edit);
        et.setFocusableInTouchMode(edit);
      }
    for (Spinner sp : allSpinners)
      if (sp != null)
        sp.setEnabled(edit);
    int addVis = edit ? View.VISIBLE : View.GONE;
    addMotorButton.setVisibility(addVis);
    addRepairButton.setVisibility(addVis);
    addSchemeButton.setVisibility(addVis);
    addControlPanelButton.setVisibility(addVis);
    addPhotoButton.setVisibility(addVis);
    btnEdit.setVisibility(edit ? View.GONE : View.VISIBLE);
    btnCopyAll.setVisibility(edit ? View.GONE : View.VISIBLE);
    saveButton.setVisibility(edit ? View.VISIBLE : View.GONE);
    deleteButton.setVisibility((edit && !isNew) ? View.VISIBLE : View.GONE);
    int secVis = edit ? View.GONE : View.VISIBLE;
    sectionCopyInfo.setVisibility(secVis);
    sectionCopyTransmission.setVisibility(secVis);
    sectionCopyMotors.setVisibility(secVis);
    sectionCopyRepairs.setVisibility(secVis);
    sectionCopyNotes.setVisibility(secVis);
    if (getSupportActionBar() != null)
      getSupportActionBar().setTitle(edit ? (isNew ? "⚙️ Новая единица" : "✏️ Редактирование")
          : "⚙️ " + (unit.getName() != null ? unit.getName() : "Единица"));
    rebuildMotorRows();
    rebuildRepairRows();
    updatePhotoUI();
  }

  // ==================== Загрузка / UI ====================

  private void loadLists() {
    assignments.clear();
    if (unit.getMotorAssignments() != null)
      assignments.addAll(unit.getMotorAssignments());
    repairs.clear();
    if (unit.getRepairRecords() != null)
      repairs.addAll(unit.getRepairRecords());
    schemePaths.clear();
    if (unit.getElectricalSchemes() != null)
      schemePaths.addAll(unit.getElectricalSchemes());
    panelPaths.clear();
    if (unit.getControlPanels() != null)
      panelPaths.addAll(unit.getControlPanels());
    photoPaths.clear();
    if (unit.getPhotos() != null)
      photoPaths.addAll(unit.getPhotos());
  }

  private void updateUI() {
    setText(nameInput, unit.getName());
    setText(locationInput, unit.getLocation());
    setText(connectionPointInput, unit.getConnectionPoint());
    setText(notesInput, unit.getNotes());
    selectStr(operationModeSpinner, OPERATION_MODES, unit.getOperationMode());
    selectStr(transmissionTypeSpinner, TechUnit.TRANSMISSION_TYPES, unit.getTransmissionType());
    setText(innerDiameterInput,
        unit.getInnerDiameter() > 0 ? df.format(unit.getInnerDiameter()) : "");
    selectStr(couplingTypeSpinner, TechUnit.COUPLING_TYPES, unit.getCouplingType());
    setText(couplingOuterDiameterInput,
        unit.getCouplingOuterDiameter() > 0 ? df.format(unit.getCouplingOuterDiameter()) : "");
    setText(couplingLengthInput,
        unit.getCouplingLength() > 0 ? df.format(unit.getCouplingLength()) : "");
    setText(couplingBoltCountInput,
        unit.getCouplingBoltCount() > 0 ? String.valueOf(unit.getCouplingBoltCount()) : "");
    setText(couplingBoltDiameterInput,
        unit.getCouplingBoltDiameter() > 0 ? df.format(unit.getCouplingBoltDiameter()) : "");
    selectStr(pulleyTypeSpinner, TechUnit.PULLEY_TYPES, unit.getPulleyType());
    setText(pulleyOuterDiameterInput,
        unit.getPulleyOuterDiameter() > 0 ? df.format(unit.getPulleyOuterDiameter()) : "");
    setText(pulleyWidthInput, unit.getPulleyWidth() > 0 ? df.format(unit.getPulleyWidth()) : "");
    setText(pulleyGroovesInput,
        unit.getPulleyGrooves() > 0 ? String.valueOf(unit.getPulleyGrooves()) : "");
    setText(pulleyGrooveAngleInput,
        unit.getPulleyGrooveAngle() > 0 ? df.format(unit.getPulleyGrooveAngle()) : "");
    selectStr(reducerConnectionTypeSpinner, TechUnit.REDUCER_CONNECTION_TYPES,
        unit.getReducerConnectionType());
    setText(reducerOutputShaftDiameterInput,
        unit.getReducerOutputShaftDiameter() > 0 ? df.format(unit.getReducerOutputShaftDiameter())
            : "");
    setText(reducerMountingDistanceInput,
        unit.getReducerMountingDistance() > 0 ? df.format(unit.getReducerMountingDistance()) : "");
    setText(reducerMountingTypeInput, unit.getReducerMountingType());
    updateTransmissionBlocks();
    rebuildMotorRows();
    rebuildRepairRows();
    schemeAdapter.notifyDataSetChanged();
    panelAdapter.notifyDataSetChanged();
    photoAdapter.notifyDataSetChanged();
    updatePhotoUI();
    updateCompletion();
  }

  private void updateTransmissionBlocks() {
    String t = str(transmissionTypeSpinner);
    couplingBlock.setVisibility("Полумуфта".equals(t) ? View.VISIBLE : View.GONE);
    pulleyBlock.setVisibility("Шкив".equals(t) ? View.VISIBLE : View.GONE);
    reducerBlock.setVisibility("Моторедуктор".equals(t) ? View.VISIBLE : View.GONE);
    updateCompletion();
  }

  // ==================== Визуализация заполнения ====================

  private void updateCompletion() {
    if (completionProgress == null || completionText == null)
      return;
    int total = 11, filled = 0;
    if (!getText(nameInput).isEmpty())
      filled++;
    if (!getText(locationInput).isEmpty())
      filled++;
    if (!getText(connectionPointInput).isEmpty())
      filled++;
    if (parseDouble(getText(innerDiameterInput)) > 0)
      filled++;
    if (transmissionDetailFilled())
      filled++;
    if (!assignments.isEmpty())
      filled++;
    if (!repairs.isEmpty())
      filled++;
    if (!schemePaths.isEmpty())
      filled++;
    if (!panelPaths.isEmpty())
      filled++;
    if (!photoPaths.isEmpty())
      filled++;
    if (!getText(notesInput).isEmpty())
      filled++;
    int pct = Math.round(filled * 100f / total);
    completionProgress.setProgress(pct);
    completionText.setText("Заполнено: " + pct + "%  (" + filled + "/" + total + ")");
  }

  private boolean transmissionDetailFilled() {
    String t = str(transmissionTypeSpinner);
    if ("Полумуфта".equals(t))
      return parseDouble(getText(couplingOuterDiameterInput)) > 0
          || parseDouble(getText(couplingLengthInput)) > 0
          || parseDouble(getText(couplingBoltCountInput)) > 0;
    if ("Шкив".equals(t))
      return parseDouble(getText(pulleyOuterDiameterInput)) > 0
          || parseDouble(getText(pulleyWidthInput)) > 0
          || parseDouble(getText(pulleyGroovesInput)) > 0;
    if ("Моторедуктор".equals(t))
      return parseDouble(getText(reducerOutputShaftDiameterInput)) > 0
          || parseDouble(getText(reducerMountingDistanceInput)) > 0;
    return false;
  }

  private void updatePhotoUI() {
    updateOnePhotoSection(addSchemeButton, schemeContainer, schemePaths.size(), "схему");
    updateOnePhotoSection(addControlPanelButton, controlPanelContainer, panelPaths.size(), "пульт");
    updateOnePhotoSection(addPhotoButton, photoContainer, photoPaths.size(), "фото");
  }

  private void updateOnePhotoSection(Button btn, View container, int count, String word) {
    if (container != null)
      container.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
    if (btn != null) {
      btn.setText(count >= MAX_PHOTOS ? "📸 Максимум (" + MAX_PHOTOS + ")"
          : "📸 Добавить " + word + " (" + count + "/" + MAX_PHOTOS + ")");
      btn.setEnabled(count < MAX_PHOTOS);
    }
  }

  // ==================== Двигатели ====================

  private void selectMotor() {
    List<ElectricMotor> motors = motorStorageManager.getAllMotors();
    if (motors.isEmpty()) {
      toast("Нет сохранённых двигателей");
      return;
    }
    String[] names = new String[motors.size()];
    for (int i = 0; i < motors.size(); i++) {
      ElectricMotor m = motors.get(i);
      names[i] = m.getBrand() + " | " + m.getPower() + " кВт | " + m.getRpm() + " об/мин";
    }
    new AlertDialog.Builder(this).setTitle("Выберите двигатель")
        .setItems(names, (d, w) -> showPurposeDialog(motors.get(w)))
        .setNegativeButton("Отмена", null).show();
  }

  private void showPurposeDialog(ElectricMotor motor) {
    EditText input = new EditText(this);
    input.setHint("Назначение двигателя");
    new AlertDialog.Builder(this).setTitle("Назначение: " + motor.getBrand()).setView(input)
        .setPositiveButton("Добавить", (d, w) -> {
          String purpose = input.getText().toString().trim();
          if (purpose.isEmpty())
            purpose = "Не указано";
          assignments.add(new TechUnit.MotorAssignment(motor.getId(), motor.getBrand(),
              motor.getPower(), motor.getRpm(), purpose));
          rebuildMotorRows();
          toast("✅ Двигатель добавлен");
        }).setNegativeButton("Отмена", null).show();
  }

  private void rebuildMotorRows() {
    motorsContainer.removeAllViews();
    for (int i = 0; i < assignments.size(); i++) {
      final int idx = i;
      TechUnit.MotorAssignment a = assignments.get(i);
      TextView row = new TextView(this);
      row.setText("• " + a.getDisplayName());
      row.setTextColor(getColor(R.color.text_primary));
      row.setTextSize(13);
      row.setPadding(dp(8), dp(8), dp(8), dp(8));
      row.setBackgroundColor(getColor(R.color.surface));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.bottomMargin = dp(4);
      row.setLayoutParams(lp);
      if (currentMode == MODE_EDIT) {
        row.setOnLongClickListener(v -> {
          new AlertDialog.Builder(this).setTitle("Удалить двигатель?")
              .setPositiveButton("Удалить", (d, w) -> {
                assignments.remove(idx);
                rebuildMotorRows();
              }).setNegativeButton("Отмена", null).show();
          return true;
        });
      }
      motorsContainer.addView(row);
    }
    updateCompletion();
  }

  // ==================== Ремонты ====================

  private void showAddRepairDialog() {
    if (assignments.isEmpty()) {
      toast("Сначала добавьте двигатели");
      return;
    }
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(16);
    root.setPadding(pad, pad, pad, pad);

    Spinner motorSpinner = new Spinner(this);
    String[] motorNames = new String[assignments.size()];
    for (int i = 0; i < assignments.size(); i++)
      motorNames[i] = assignments.get(i).getMotorBrand() + " (" + assignments.get(i).getPurpose()
          + ")";
    setAdapter(motorSpinner, motorNames);
    root.addView(motorSpinner);

    Spinner typeSpinner = new Spinner(this);
    setAdapter(typeSpinner, REPAIR_TYPES);
    root.addView(typeSpinner);

    final long[] selectedDate = { System.currentTimeMillis() };
    TextView dateText = new TextView(this);
    dateText.setText(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date()));
    dateText.setTextColor(getColor(R.color.accent));
    dateText.setPadding(dp(8), dp(12), dp(8), dp(12));
    dateText.setOnClickListener(v -> {
      Calendar c = Calendar.getInstance();
      new DatePickerDialog(this, (view, y, m, d) -> {
        Calendar cal = Calendar.getInstance();
        cal.set(y, m, d);
        selectedDate[0] = cal.getTimeInMillis();
        dateText
            .setText(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(cal.getTime()));
      }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    });
    root.addView(dateText);

    EditText descInput = new EditText(this);
    descInput.setHint("Описание работ");
    root.addView(descInput);

    new AlertDialog.Builder(this).setTitle("📊 Запись о ремонте").setView(root)
        .setPositiveButton("Сохранить", (d, w) -> {
          int mi = motorSpinner.getSelectedItemPosition();
          if (mi < 0 || mi >= assignments.size()) {
            toast("Выберите двигатель");
            return;
          }
          TechUnit.MotorAssignment ma = assignments.get(mi);
          String desc = descInput.getText().toString().trim();
          if (desc.isEmpty())
            desc = "Работы выполнены";
          repairs.add(new TechUnit.RepairRecord(ma.getMotorId(), ma.getMotorBrand(),
              selectedDate[0], desc, str(typeSpinner)));
          rebuildRepairRows();
          toast("✅ Запись добавлена");
        }).setNegativeButton("Отмена", null).show();
  }

  private void rebuildRepairRows() {
    repairsContainer.removeAllViews();
    for (int i = 0; i < repairs.size(); i++) {
      final int idx = i;
      TechUnit.RepairRecord r = repairs.get(i);
      TextView row = new TextView(this);
      row.setText("• " + r.getDisplayName() + "\n  " + r.getWorkDescription());
      row.setTextColor(getColor(R.color.text_primary));
      row.setTextSize(12);
      row.setPadding(dp(8), dp(8), dp(8), dp(8));
      row.setBackgroundColor(getColor(R.color.surface));
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
      lp.bottomMargin = dp(4);
      row.setLayoutParams(lp);
      if (currentMode == MODE_EDIT) {
        row.setOnLongClickListener(v -> {
          new AlertDialog.Builder(this).setTitle("Удалить запись?")
              .setPositiveButton("Удалить", (d, w) -> {
                repairs.remove(idx);
                rebuildRepairRows();
              }).setNegativeButton("Отмена", null).show();
          return true;
        });
      }
      repairsContainer.addView(row);
    }
    updateCompletion();
  }

  // ==================== Фото ====================

  private void pickPhotos(int target) {
    pendingPhotoTarget = target;
    new AlertDialog.Builder(this).setTitle("Источник фото")
        .setItems(new String[] { "📁 Галерея (несколько)", "📂 Файловый менеджер" }, (d, w) -> {
          if (w == 0) {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(Intent.createChooser(i, "Выберите фото"), REQ_GALLERY);
          } else {
            Intent i = new Intent(this, FileManagerActivity.class);
            i.putExtra(FileManagerActivity.EXTRA_PICK_MODE, true);
            i.putExtra(FileManagerActivity.EXTRA_PICK_EXTENSIONS,
                new String[] { "jpg", "jpeg", "png", "webp", "bmp", "gif" });
            startActivityForResult(i, REQ_FILE_PHOTO);
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private List<String> targetList() {
    return pendingPhotoTarget == 0 ? schemePaths
        : pendingPhotoTarget == 1 ? panelPaths : photoPaths;
  }

  private PhotoAdapter targetAdapter() {
    return pendingPhotoTarget == 0 ? schemeAdapter
        : pendingPhotoTarget == 1 ? panelAdapter : photoAdapter;
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (resultCode != RESULT_OK || data == null)
      return;
    List<String> list = targetList();
    if (requestCode == REQ_GALLERY) {
      List<Uri> uris = new ArrayList<>();
      if (data.getData() != null)
        uris.add(data.getData());
      else if (data.getClipData() != null)
        for (int i = 0; i < data.getClipData().getItemCount(); i++)
          uris.add(data.getClipData().getItemAt(i).getUri());
      for (Uri uri : uris) {
        if (list.size() >= MAX_PHOTOS)
          break;
        copyUriToUnit(uri, list);
      }
      targetAdapter().notifyDataSetChanged();
      updatePhotoUI();
      updateCompletion();
    } else if (requestCode == REQ_FILE_PHOTO) {
      List<String> paths = data.getStringArrayListExtra(FileManagerActivity.EXTRA_PICKED_PATHS);
      if (paths == null || paths.isEmpty()) {
        String single = data.getStringExtra(FileManagerActivity.EXTRA_PICKED_PATH);
        if (single != null) {
          paths = new ArrayList<>();
          paths.add(single);
        }
      }
      if (paths != null)
        for (String p : paths) {
          if (list.size() >= MAX_PHOTOS)
            break;
          copyFileToUnit(new File(p), list);
        }
      targetAdapter().notifyDataSetChanged();
      updatePhotoUI();
      updateCompletion();
    }
  }

  private void copyUriToUnit(Uri uri, List<String> list) {
    try {
      File dir = storageManager.getTechUnitFolder(unit.getId());
      if (!dir.exists())
        dir.mkdirs();
      File dst = new File(dir, "img_" + System.currentTimeMillis() + "_" + list.size() + ".jpg");
      try (InputStream in = getContentResolver().openInputStream(uri);
          FileOutputStream out = new FileOutputStream(dst)) {
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) != -1)
          out.write(buf, 0, r);
      }
      list.add(dst.getAbsolutePath());
    } catch (Exception e) {
      log.logError("copyUri", e);
    }
  }

  private void copyFileToUnit(File src, List<String> list) {
    if (!src.exists())
      return;
    try {
      File dir = storageManager.getTechUnitFolder(unit.getId());
      if (!dir.exists())
        dir.mkdirs();
      File dst = new File(dir, "img_" + System.currentTimeMillis() + "_" + list.size() + ".jpg");
      try (java.io.FileInputStream in = new java.io.FileInputStream(src);
          FileOutputStream out = new FileOutputStream(dst)) {
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) != -1)
          out.write(buf, 0, r);
      }
      list.add(dst.getAbsolutePath());
    } catch (Exception e) {
      log.logError("copyFile", e);
    }
  }

  private void openPhotos(List<String> paths, int pos) {
    if (pos >= 0 && pos < paths.size())
      ImagePreviewActivity.start(this, new ArrayList<>(paths), pos);
  }

  private void deletePhoto(List<String> paths, int pos, PhotoAdapter adapter) {
    if (currentMode != MODE_EDIT) {
      toast("Перейдите в режим редактирования");
      return;
    }
    if (pos < 0 || pos >= paths.size())
      return;
    new AlertDialog.Builder(this).setTitle("Удалить фото?").setPositiveButton("Удалить", (d, w) -> {
      new File(paths.get(pos)).delete();
      paths.remove(pos);
      adapter.notifyDataSetChanged();
      updatePhotoUI();
      updateCompletion();
    }).setNegativeButton("Отмена", null).show();
  }

  // ==================== Сохранение ====================

  private void save() {
    String name = getText(nameInput);
    if (name.isEmpty()) {
      toast("Введите название");
      nameInput.requestFocus();
      return;
    }
    String location = getText(locationInput);
    if (location.isEmpty()) {
      toast("Введите расположение");
      locationInput.requestFocus();
      return;
    }

    unit.setName(name);
    unit.setLocation(location);
    unit.setOperationMode(str(operationModeSpinner));
    unit.setConnectionPoint(getText(connectionPointInput));
    unit.setNotes(getText(notesInput));
    unit.setTransmissionType(str(transmissionTypeSpinner));
    unit.setInnerDiameter(parseDouble(getText(innerDiameterInput)));
    unit.setCouplingType(str(couplingTypeSpinner));
    unit.setCouplingOuterDiameter(parseDouble(getText(couplingOuterDiameterInput)));
    unit.setCouplingLength(parseDouble(getText(couplingLengthInput)));
    unit.setCouplingBoltCount((int) parseDouble(getText(couplingBoltCountInput)));
    unit.setCouplingBoltDiameter(parseDouble(getText(couplingBoltDiameterInput)));
    unit.setPulleyType(str(pulleyTypeSpinner));
    unit.setPulleyOuterDiameter(parseDouble(getText(pulleyOuterDiameterInput)));
    unit.setPulleyWidth(parseDouble(getText(pulleyWidthInput)));
    unit.setPulleyGrooves((int) parseDouble(getText(pulleyGroovesInput)));
    unit.setPulleyGrooveAngle(parseDouble(getText(pulleyGrooveAngleInput)));
    unit.setReducerConnectionType(str(reducerConnectionTypeSpinner));
    unit.setReducerOutputShaftDiameter(parseDouble(getText(reducerOutputShaftDiameterInput)));
    unit.setReducerMountingDistance(parseDouble(getText(reducerMountingDistanceInput)));
    unit.setReducerMountingType(getText(reducerMountingTypeInput));
    unit.setMotorAssignments(assignments);
    unit.setRepairRecords(repairs);
    unit.setElectricalSchemes(schemePaths);
    unit.setControlPanels(panelPaths);
    unit.setPhotos(photoPaths);

    if (storageManager.saveTechUnit(unit)) {
      toast("✅ Сохранено");
      isNew = false;
      switchMode(MODE_VIEW);
      updateUI();
    } else
      toast("❌ Ошибка сохранения");
  }

  private void confirmDelete() {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить \"" + unit.getName() + "\"?").setPositiveButton("Удалить", (d, w) -> {
          if (storageManager.deleteTechUnit(unit.getId())) {
            toast("✅ Удалено");
            finish();
          } else
            toast("❌ Ошибка");
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== Копирование ====================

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

  private void copyInfo() {
    copyToClipboard("Информация",
        "📋 Информация\nНазвание: " + val(nameInput) + "\nРасположение: " + val(locationInput)
            + "\nХарактер работы: " + str(operationModeSpinner) + "\nМесто подключения: "
            + val(connectionPointInput));
  }

  private void copyTransmission() {
    StringBuilder sb = new StringBuilder("⚙️ Передача крутящего момента\nТип: ")
        .append(str(transmissionTypeSpinner)).append("\nВнутренний диаметр: ")
        .append(val(innerDiameterInput)).append(" мм");
    String t = str(transmissionTypeSpinner);
    if ("Полумуфта".equals(t))
      sb.append("\nТип полумуфты: ").append(str(couplingTypeSpinner)).append("\nНаружный диаметр: ")
          .append(val(couplingOuterDiameterInput)).append(" мм").append("\nДлина: ")
          .append(val(couplingLengthInput)).append(" мм").append("\nБолтов: ")
          .append(val(couplingBoltCountInput)).append("\nДиаметр болтов: ")
          .append(val(couplingBoltDiameterInput)).append(" мм");
    else if ("Шкив".equals(t))
      sb.append("\nТип шкива: ").append(str(pulleyTypeSpinner)).append("\nНаружный диаметр: ")
          .append(val(pulleyOuterDiameterInput)).append(" мм").append("\nШирина: ")
          .append(val(pulleyWidthInput)).append(" мм").append("\nРучьёв: ")
          .append(val(pulleyGroovesInput)).append("\nУгол ручья: ")
          .append(val(pulleyGrooveAngleInput)).append("°");
    else if ("Моторедуктор".equals(t))
      sb.append("\nСоединение: ").append(str(reducerConnectionTypeSpinner))
          .append("\nВыходной вал: ").append(val(reducerOutputShaftDiameterInput)).append(" мм")
          .append("\nМежосевое: ").append(val(reducerMountingDistanceInput)).append(" мм")
          .append("\nМонтаж: ").append(val(reducerMountingTypeInput));
    copyToClipboard("Передача", sb.toString());
  }

  private void copyMotors() {
    StringBuilder sb = new StringBuilder("🔌 Двигатели (").append(assignments.size()).append(")\n");
    for (TechUnit.MotorAssignment a : assignments)
      sb.append("• ").append(a.getDisplayName()).append("\n");
    copyToClipboard("Двигатели", sb.toString());
  }

  private void copyRepairs() {
    StringBuilder sb = new StringBuilder("📊 Ремонт (").append(repairs.size()).append(")\n");
    for (TechUnit.RepairRecord r : repairs)
      sb.append("• ").append(r.getDisplayName()).append(" — ").append(r.getWorkDescription())
          .append("\n");
    copyToClipboard("Ремонт", sb.toString());
  }

  private void copyAll() {
    StringBuilder sb = new StringBuilder();
    sb.append("⚙️ ").append(val(nameInput)).append(" (").append(val(locationInput)).append(")\n\n");
    sb.append("Характер работы: ").append(str(operationModeSpinner)).append("\n");
    sb.append("Подключение: ").append(val(connectionPointInput)).append("\n\n");
    sb.append("Передача: ").append(str(transmissionTypeSpinner)).append(", Øвн ")
        .append(val(innerDiameterInput)).append(" мм\n\n");
    sb.append("Двигатели (").append(assignments.size()).append("):\n");
    for (TechUnit.MotorAssignment a : assignments)
      sb.append("• ").append(a.getDisplayName()).append("\n");
    sb.append("\nРемонт (").append(repairs.size()).append("):\n");
    for (TechUnit.RepairRecord r : repairs)
      sb.append("• ").append(r.getDisplayName()).append("\n");
    sb.append("\nФото: схемы ").append(schemePaths.size()).append(", пульты ")
        .append(panelPaths.size()).append(", общие ").append(photoPaths.size());
    if (!getText(notesInput).isEmpty())
      sb.append("\n\nЗаметки: ").append(getText(notesInput));
    copyToClipboard("Тех. единица", sb.toString());
  }

  // ==================== Хелперы ====================

  private String getText(EditText et) {
    return et != null ? et.getText().toString().trim() : "";
  }

  private void setText(EditText et, String v) {
    if (et != null)
      et.setText(v != null ? v : "");
  }

  private String str(Spinner s) {
    if (s == null)
      return "";
    Object o = s.getSelectedItem();
    return o != null ? o.toString() : "";
  }

  private void selectStr(Spinner s, String[] items, String v) {
    if (s == null || items == null || TextUtils.isEmpty(v))
      return;
    for (int i = 0; i < items.length; i++)
      if (items[i].equals(v)) {
        s.setSelection(i);
        return;
      }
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

  private int dp(int v) {
    return Math.round(v * getResources().getDisplayMetrics().density);
  }

  private void toast(String m) {
    Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
  }

  // ==================== PhotoAdapter ====================

  private static class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.VH> {
    private final List<String> photos;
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
      Bitmap bmp = BitmapFactory.decodeFile(photos.get(pos));
      if (bmp != null)
        h.iv.setImageBitmap(bmp);
      h.iv.setOnClickListener(v -> click.onClick(pos));
      h.del.setOnClickListener(v -> delete.onDelete(pos));
    }

    @Override
    public int getItemCount() {
      return photos.size();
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