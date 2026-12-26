package com.example.aliwir;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MotorStorageManager {

    private static final String MOTORS_FOLDER = "electric_motors";
    private static final String MOTORS_INDEX_FILE = "motors_index.json";

    private final Context context;
    private final File motorsDir;
    private final File backupDir; // ★ files/backups/motors
    private final Gson gson;
    private final MealseLogger log; // ★ был ParserLogger

    public MotorStorageManager(Context context) {
        this.context = context.getApplicationContext();
        this.motorsDir = new File(this.context.getFilesDir(), MOTORS_FOLDER);
        this.backupDir = new File(new File(this.context.getFilesDir(), "backups"), "motors");
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.log = MealseLogger.get(this.context, "MotorStorage");

        if (!motorsDir.exists()) motorsDir.mkdirs();
        if (!backupDir.exists()) backupDir.mkdirs();
        log.log("MotorStorageManager initialized, dir=" + motorsDir.getAbsolutePath());
    }

    // ==================== CRUD (из Barsic, логгер заменён) ====================

    public boolean saveMotor(ElectricMotor motor) {
        if (motor == null || motor.getId() == null) {
            log.warn("saveMotor: invalid motor data");
            return false;
        }
        try {
            File motorFolder = new File(motorsDir, motor.getId());
            if (!motorFolder.exists()) motorFolder.mkdirs();

            File dataFile = new File(motorFolder, "data.json");
            try (FileWriter writer = new FileWriter(dataFile)) {
                gson.toJson(motor, writer);
            }
            updateIndex(motor);
            log.log("Motor saved: " + motor.getBrand() + " (ID: " + motor.getId() + ")");
            return true;
        } catch (IOException e) {
            log.logError("Error saving motor", e);
            return false;
        }
    }

    public List<ElectricMotor> getAllMotors() {
        List<ElectricMotor> motors = new ArrayList<>();
        File indexFile = new File(motorsDir, MOTORS_INDEX_FILE);
        if (!indexFile.exists()) { scanAllMotors(); return getAllMotors(); }
        try (FileReader reader = new FileReader(indexFile)) {
            Type listType = new TypeToken<List<ElectricMotor>>() {}.getType();
            List<ElectricMotor> loaded = gson.fromJson(reader, listType);
            if (loaded != null) motors.addAll(loaded);
        } catch (Exception e) {
            log.logError("Error reading motors index", e);
            scanAllMotors();
            return getAllMotors();
        }
        return motors;
    }

    public ElectricMotor getMotorById(String id) {
        if (id == null) return null;
        File dataFile = new File(new File(motorsDir, id), "data.json");
        if (!dataFile.exists()) return null;
        try (FileReader reader = new FileReader(dataFile)) {
            return gson.fromJson(reader, ElectricMotor.class);
        } catch (Exception e) {
            log.logError("Error loading motor: " + id, e);
            return null;
        }
    }

    public boolean deleteMotor(String id) {
        if (id == null) return false;
        File motorFolder = new File(motorsDir, id);
        if (!motorFolder.exists()) return false;
        boolean deleted = deleteRecursive(motorFolder);
        if (deleted) rebuildIndex();
        return deleted;
    }

    public boolean addPhotoToMotor(String motorId, String photoPath) {
        ElectricMotor motor = getMotorById(motorId);
        if (motor == null) return false;
        motor.addPhotoPath(photoPath);
        return saveMotor(motor);
    }

    public boolean removePhotoFromMotor(String motorId, String photoPath) {
        ElectricMotor motor = getMotorById(motorId);
        if (motor == null) return false;
        motor.removePhotoPath(photoPath);
        File photoFile = new File(photoPath);
        if (photoFile.exists()) photoFile.delete();
        return saveMotor(motor);
    }

    public File getMotorFolder(String motorId) { return new File(motorsDir, motorId); }
    public File getMotorsRootFolder() { return motorsDir; }

    // ==================== ★ БЕКАП / ВОССТАНОВЛЕНИЕ ====================

    /** Архив всего electric_motors/ → files/backups/motors/motors_backup_ГГГГ-ММ-ДД_ЧЧ-ММ-СС.zip */
    public boolean createBackup() {
        if (!motorsDir.exists()) { log.warn("createBackup: no motors dir"); return false; }
        String ts = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        File outFile = new File(backupDir, "motors_backup_" + ts + ".zip");
        try {
            java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(
                new java.io.BufferedOutputStream(new java.io.FileOutputStream(outFile)));
            zipRecursive(motorsDir, motorsDir, zos);
            zos.finish();
            zos.close();
            log.log("Backup created: " + outFile.getName());
            return true;
        } catch (IOException e) {
            log.logError("createBackup", e);
            if (outFile.exists()) outFile.delete();
            return false;
        }
    }

    /** Последний бекап по алфавиту имени (= хронология). */
    public String getLatestBackup() {
        File[] files = backupDir.listFiles();
        if (files == null) return null;
        String latest = null;
        for (File f : files) {
            String n = f.getName();
            if (f.isFile() && n.startsWith("motors_backup_") && n.endsWith(".zip")) {
                if (latest == null || n.compareTo(latest) > 0) latest = n;
            }
        }
        return latest != null ? new File(backupDir, latest).getAbsolutePath() : null;
    }

    /** Восстановление: очищает motorsDir, распаковывает zip. Текущее состояние бэкапится автоматически. */
    public boolean restoreFromBackup(String backupPath) {
        if (backupPath == null) return false;
        File zipFile = new File(backupPath);
        if (!zipFile.exists()) return false;
        createBackup(); // страховочный бекап перед заменой
        try {
            deleteRecursive(motorsDir);
            motorsDir.mkdirs();
            java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                File out = new File(motorsDir, e.getName());
                // zip-slip guard
                if (!out.getCanonicalPath().startsWith(motorsDir.getCanonicalPath() + File.separator))
                    continue;
                if (e.isDirectory()) { out.mkdirs(); continue; }
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (java.io.InputStream in = zf.getInputStream(e);
                     java.io.OutputStream os = new java.io.FileOutputStream(out)) {
                    byte[] buf = new byte[8192]; int r;
                    while ((r = in.read(buf)) != -1) os.write(buf, 0, r);
                }
            }
            zf.close();
            rebuildIndex();
            log.log("Restored from backup: " + backupPath);
            return true;
        } catch (Exception e) {
            log.logError("restoreFromBackup", e);
            return false;
        }
    }

    // ==================== Внутренние ====================

    private void zipRecursive(File root, File current, java.util.zip.ZipOutputStream zos) throws IOException {
        File[] kids = current.listFiles();
        if (kids == null) return;
        for (File f : kids) {
            String entryName = root.toURI().relativize(f.toURI()).getPath();
            if (f.isDirectory()) {
                zos.putNextEntry(new java.util.zip.ZipEntry(entryName + "/"));
                zos.closeEntry();
                zipRecursive(root, f, zos);
            } else {
                zos.putNextEntry(new java.util.zip.ZipEntry(entryName));
                try (java.io.FileInputStream fis = new java.io.FileInputStream(f)) {
                    byte[] buf = new byte[8192]; int r;
                    while ((r = fis.read(buf)) != -1) zos.write(buf, 0, r);
                }
                zos.closeEntry();
            }
        }
    }

    private void updateIndex(ElectricMotor motor) {
        List<ElectricMotor> motors = getAllMotors();
        boolean found = false;
        for (int i = 0; i < motors.size(); i++) {
            if (motors.get(i).getId().equals(motor.getId())) { motors.set(i, motor); found = true; break; }
        }
        if (!found) motors.add(motor);
        saveIndex(motors);
    }

    private void rebuildIndex() { scanAllMotors(); }

    private void saveIndex(List<ElectricMotor> motors) {
        try (FileWriter writer = new FileWriter(new File(motorsDir, MOTORS_INDEX_FILE))) {
            gson.toJson(motors, writer);
        } catch (IOException e) { log.logError("Error saving index", e); }
    }

    private void scanAllMotors() {
        List<ElectricMotor> motors = new ArrayList<>();
        File[] folders = motorsDir.listFiles();
        if (folders != null) for (File folder : folders) {
            if (!folder.isDirectory()) continue;
            File dataFile = new File(folder, "data.json");
            if (!dataFile.exists()) continue;
            try (FileReader reader = new FileReader(dataFile)) {
                ElectricMotor m = gson.fromJson(reader, ElectricMotor.class);
                if (m != null) motors.add(m);
            } catch (Exception e) { log.logError("scan motor: " + folder.getName(), e); }
        }
        saveIndex(motors);
    }

    private static boolean deleteRecursive(File file) {
        if (file == null || !file.exists()) return true;
        if (file.isDirectory()) {
            File[] kids = file.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        return file.delete();
    }

    public void close() { /* MealseLogger — singleton, не закрываем */ }
}