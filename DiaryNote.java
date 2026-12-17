package com.example.aliwir;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Serializable;

public class DiaryNote implements Serializable {
  private static final long serialVersionUID = 1L;

  private String fileName;
  private String title;
  private String content;
  private String key;
  private long createdAt;
  private long updatedAt;

  public DiaryNote() {
    this.createdAt = System.currentTimeMillis();
    this.updatedAt = System.currentTimeMillis();
  }

  public DiaryNote(String fileName, String title, String content, String key) {
    this();
    this.fileName = fileName; this.title = title; this.content = content; this.key = key;
  }

  public void updateFromFile(File file) throws IOException {
    this.fileName = file.getName();
    StringBuilder sb = new StringBuilder();
    try (BufferedReader r = new BufferedReader(new FileReader(file))) {
      String line;
      while ((line = r.readLine()) != null) sb.append(line).append("\n");
    }
    this.content = sb.toString();
  }

  public String getFileName() { return fileName; }
  public void setFileName(String v) { this.fileName = v; }
  public String getTitle() { return title; }
  public void setTitle(String v) { this.title = v; }
  public String getContent() { return content; }
  public void setContent(String v) { this.content = v; }
  public String getKey() { return key; }
  public void setKey(String v) { this.key = v; }
  public long getCreatedAt() { return createdAt; }
  public void setCreatedAt(long v) { this.createdAt = v; }
  public long getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(long v) { this.updatedAt = v; }
}