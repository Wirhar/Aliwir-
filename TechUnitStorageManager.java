package com.example.aliwir;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class TechUnitStorageManager {

    private static final String TECH_UNITS_FOLDER = "tech_units";
    private static final String INDEX_FILE = "tech_units_index.json";

    private final Context context;
    private final File unitsDir;
    private final File backupDir; // files/backups/techunits
    private final Gson gson;
    private final MealseLogger log;

    public TechUnitStorageManager(Context context) {
        this.context = context.getApplicationContext();
        this.unitsDir = new File(this.context.getFilesDir(), TECH_UNITS_FOLDER);
        this.backupDir = new File(new File(this.context.getFilesDir(), "backups"), "techunits");
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.log = MealseLogger.get(this.context, "TechUnitStorage");
        if (!unitsDir.exists()) unitsDir.mkdirs();
        if (!backupDir.exists()) backupDir.mkdirs();
    }

    // ==================== CRUD ====================

    public boolean saveTechUnit(TechUnit unit) {
        if (unit == null || unit.getId() == null) return false;
        try {
            File folder = new File(unitsDir, unit.getId());
            if (!folder.exists()) folder.mkdirs();
            try (FileWriter w = new FileWriter(new File(folder, "data.json"))) { gson.toJson(unit, w); }
            updateIndex(unit);
            return true;
        } catch (IOException e) { log.logError("saveTechUnit", e); return false; }
    }

    public List<TechUnit> getAllTechUnits() {
        List<TechUnit> units = new ArrayList<>();
        File index = new File(unitsDir, INDEX_FILE);
        if (!index.exists()) { scanAll(); return getAllTechUnits(); }
        try (FileReader r = new FileReader(index)) {
            Type t = new TypeToken<List<TechUnit>>() {}.getType();
            List<TechUnit> loaded = gson.fromJson(r, t);
            if (loaded != null) units.addAll(loaded);
        } catch (Exception e) { log.logError("readIndex", e); scanAll(); return getAllTechUnits(); }
        return units;
    }

    public TechUnit getTechUnitById(String id) {
        if (id == null) return null;
        File f = new File(new File(unitsDir, id), "data.json");
        if (!f.exists()) return null;
        try (FileReader r = new FileReader(f)) { return gson.fromJson(r, TechUnit.class); }
        catch (Exception e) { log.logError("getTechUnitById", e); return null; }
    }

    public boolean deleteTechUnit(String id) {
        if (id == null) return false;
        File folder = new File(unitsDir, id);
        if (!folder.exists()) return false;
        boolean ok = deleteRecursive(folder);
        if (ok) scanAll();
        return ok;
    }

    public File getTechUnitFolder(String id) { return new File(unitsDir, id); }
    public File getTechUnitsRootFolder() { return unitsDir; }

    private void updateIndex(TechUnit unit) {
        List<TechUnit> units = getAllTechUnits();
        boolean found = false;
        for (int i = 0; i < units.size(); i++)
            if (units.get(i).getId().equals(unit.getId())) { units.set(i, unit); found = true; break; }
        if (!found) units.add(unit);
        saveIndex(units);
    }

    private void saveIndex(List<TechUnit> units) {
        try (FileWriter w = new FileWriter(new File(unitsDir, INDEX_FILE))) { gson.toJson(units, w); }
        catch (IOException e) { log.logError("saveIndex", e); }
    }

    private void scanAll() {
        List<TechUnit> units = new ArrayList<>();
        File[] folders = unitsDir.listFiles();
        if (folders != null) for (File folder : folders) {
            if (!folder.isDirectory()) continue;
            File data = new File(folder, "data.json");
            if (!data.exists()) continue;
            try (FileReader r = new FileReader(data)) {
                TechUnit u = gson.fromJson(r, TechUnit.class);
                if (u != null) units.add(u);
            } catch (Exception e) { log.logError("scan " + folder.getName(), e); }
        }
        saveIndex(units);
    }

    // ==================== ★ JSON экспорт / импорт ====================

    /** Экспорт всех единиц в один .json (список). Возвращает путь или null. */
    public String exportAllJson() {
        List<TechUnit> units = getAllTechUnits();
        String ts = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        File out = new File(backupDir, "techunits_export_" + ts + ".json");
        try (FileWriter w = new FileWriter(out)) { gson.toJson(units, w); return out.getAbsolutePath(); }
        catch (IOException e) { log.logError("exportAllJson", e); return null; }
    }

    /** Импорт из .json: одиночная единица или список. Возвращает число импортированных. */
    public int importJson(File file) {
        try {
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new FileReader(file))) {
                String line; while ((line = r.readLine()) != null) sb.append(line);
            }
            String json = sb.toString();
            TechUnit single = null;
            try { single = gson.fromJson(json, TechUnit.class); } catch (Exception ignored) {}
            if (single != null && single.getName() != null && !single.getName().isEmpty()) {
                if (single.getId() == null || single.getId().isEmpty())
                    single.setId(String.valueOf(System.currentTimeMillis()));
                saveTechUnit(single);
                return 1;
            }
            List<TechUnit> list = null;
            try { list = gson.fromJson(json, new TypeToken<List<TechUnit>>() {}.getType()); } catch (Exception ignored) {}
            if (list != null && !list.isEmpty()) {
                int n = 0;
                for (TechUnit u : list) {
                    if (u.getId() == null || u.getId().isEmpty())
                        u.setId(String.valueOf(System.currentTimeMillis() + n));
                    saveTechUnit(u); n++;
                }
                return n;
            }
        } catch (Exception e) { log.logError("importJson", e); }
        return 0;
    }

    // ==================== ★ ZIP бекап / восстановление ====================

    /** ZIP: tech_units + electric_motors + метаданные → files/backups/techunits/ */
    public boolean createBackup() {
        String ts = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        File out = new File(backupDir, "techunits_backup_" + ts + ".zip");
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
            zipDir(unitsDir, "tech_units/", zos);
            File motorsDir = new File(context.getFilesDir(), "electric_motors");
            if (motorsDir.exists()) zipDir(motorsDir, "electric_motors/", zos);
            String meta = "{\"timestamp\":" + System.currentTimeMillis()
                    + ",\"type\":\"tech_units_and_motors\",\"techUnitsCount\":" + getAllTechUnits().size() + "}";
            zos.putNextEntry(new ZipEntry("backup_metadata.json"));
            zos.write(meta.getBytes("UTF-8"));
            zos.closeEntry();
            zos.finish();
            return true;
        } catch (Exception e) { log.logError("createBackup", e); if (out.exists()) out.delete(); return false; }
    }

    public String getLatestBackup() {
        File[] files = backupDir.listFiles();
        if (files == null) return null;
        String latest = null;
        for (File f : files) {
            String n = f.getName();
            if (f.isFile() && n.startsWith("techunits_backup_") && n.endsWith(".zip"))
                if (latest == null || n.compareTo(latest) > 0) latest = n;
        }
        return latest != null ? new File(backupDir, latest).getAbsolutePath() : null;
    }

    /** Восстановление обоих каталогов из ZIP. Перед заменой делает страховочный бекап. */
    public boolean restoreFromBackup(String zipPath) {
        File zip = new File(zipPath);
        if (!zip.exists()) return false;
        createBackup();
        File temp = new File(context.getCacheDir(), "tu_restore_" + System.currentTimeMillis());
        temp.mkdirs();
        try {
            unzip(zip, temp);
            File tu = new File(temp, "tech_units");
            if (tu.exists()) { deleteRecursive(unitsDir); unitsDir.mkdirs(); copyDir(tu, unitsDir); scanAll(); }
            File mo = new File(temp, "electric_motors");
            if (mo.exists()) {
                File motorsDir = new File(context.getFilesDir(), "electric_motors");
                deleteRecursive(motorsDir); motorsDir.mkdirs(); copyDir(mo, motorsDir);
            }
            return true;
        } catch (Exception e) { log.logError("restoreFromBackup", e); return false; }
        finally { deleteRecursive(temp); }
    }

    // ==================== Внутренние ====================

    private void zipDir(File dir, String base, ZipOutputStream zos) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String entry = base + f.getName();
            if (f.isDirectory()) {
                zos.putNextEntry(new ZipEntry(entry + "/")); zos.closeEntry();
                zipDir(f, entry + "/", zos);
            } else {
                ZipEntry e = new ZipEntry(entry); e.setTime(f.lastModified());
                zos.putNextEntry(e);
                try (FileInputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[8192]; int r;
                    while ((r = in.read(buf)) != -1) zos.write(buf, 0, r);
                }
                zos.closeEntry();
            }
        }
    }

    private void unzip(File zip, File dest) throws IOException {
        try (ZipFile zf = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            String root = dest.getCanonicalPath();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                File out = new File(dest, e.getName());
                if (!out.getCanonicalPath().startsWith(root + File.separator)) continue; // zip-slip
                if (e.isDirectory()) { out.mkdirs(); continue; }
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (InputStream in = zf.getInputStream(e); FileOutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[8192]; int r;
                    while ((r = in.read(buf)) != -1) os.write(buf, 0, r);
                }
            }
        }
    }

    private void copyDir(File src, File dst) throws IOException {
        File[] files = src.listFiles();
        if (files == null) return;
        if (!dst.exists()) dst.mkdirs();
        for (File f : files) {
            File target = new File(dst, f.getName());
            if (f.isDirectory()) copyDir(f, target);
            else try (FileInputStream in = new FileInputStream(f); FileOutputStream os = new FileOutputStream(target)) {
                byte[] buf = new byte[8192]; int r;
                while ((r = in.read(buf)) != -1) os.write(buf, 0, r);
            }
        }
    }

    private static boolean deleteRecursive(File f) {
        if (f == null || !f.exists()) return true;
        if (f.isDirectory()) { File[] k = f.listFiles(); if (k != null) for (File c : k) deleteRecursive(c); }
        return f.delete();
    }

    public void close() { /* MealseLogger singleton */ }
}