package com.example.aliwir;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EventsAdapter extends RecyclerView.Adapter<EventsAdapter.EventViewHolder> {

  public interface OnEventClickListener { void onEventClick(int position); }
  public interface OnEventDeleteListener { void onEventDelete(int position); }

  private List<CalendarEvent> events;
  private final OnEventClickListener clickListener;
  private final OnEventDeleteListener deleteListener;

  public EventsAdapter(List<CalendarEvent> events, OnEventClickListener click, OnEventDeleteListener delete) {
    this.events = events != null ? events : new ArrayList<>();
    this.clickListener = click;
    this.deleteListener = delete;
  }

  @NonNull
  @Override
  public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_calendar_event, parent, false);
    return new EventViewHolder(v);
  }

  @Override
  public void onBindViewHolder(@NonNull EventViewHolder h, int position) {
    CalendarEvent e = events.get(position);
    h.titleText.setText(e.getTitle());
    h.timeText.setText(e.getDisplayTime());
    h.dateText.setText(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(e.getDate())));
    if (e.getDescription() != null && !e.getDescription().isEmpty()) {
      h.descriptionText.setText(e.getDescription());
      h.descriptionText.setVisibility(View.VISIBLE);
    } else {
      h.descriptionText.setVisibility(View.GONE);
    }
    h.soundIcon.setVisibility(e.isHasSoundReminder() ? View.VISIBLE : View.GONE);
    h.visualIcon.setVisibility(e.isHasVisualReminder() ? View.VISIBLE : View.GONE);
    h.itemView.setOnClickListener(v -> { if (clickListener != null) clickListener.onEventClick(position); });
    h.deleteButton.setOnClickListener(v -> { if (deleteListener != null) deleteListener.onEventDelete(position); });
  }

  @Override public int getItemCount() { return events != null ? events.size() : 0; }

  public void updateData(List<CalendarEvent> newEvents) {
    this.events = newEvents != null ? newEvents : new ArrayList<>();
    notifyDataSetChanged();
  }

  public List<CalendarEvent> getEvents() { return events; }

  static class EventViewHolder extends RecyclerView.ViewHolder {
    TextView titleText, timeText, dateText, descriptionText;
    ImageView deleteButton, soundIcon, visualIcon;
    EventViewHolder(@NonNull View v) {
      super(v);
      titleText = v.findViewById(R.id.eventTitleText);
      timeText = v.findViewById(R.id.eventTimeText);
      dateText = v.findViewById(R.id.eventDateText);
      descriptionText = v.findViewById(R.id.eventDescriptionText);
      deleteButton = v.findViewById(R.id.eventDeleteButton);
      soundIcon = v.findViewById(R.id.soundIcon);
      visualIcon = v.findViewById(R.id.visualIcon);
    }
  }
}