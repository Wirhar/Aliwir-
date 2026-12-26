package com.example.aliwir; // ★

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;

import java.text.DecimalFormat;
import java.util.List;

public class MotorListAdapter extends RecyclerView.Adapter<MotorListAdapter.MotorViewHolder> {

    private List<ElectricMotor> motors;
    private final OnMotorClickListener clickListener;
    private final OnMotorLongClickListener longClickListener;
    private int selectedPosition = -1;
    private static final DecimalFormat df = new DecimalFormat("#.##");

    public interface OnMotorClickListener { void onMotorClick(int position); }
    public interface OnMotorLongClickListener { void onMotorLongClick(int position); }

    public MotorListAdapter(List<ElectricMotor> motors, OnMotorClickListener clickListener,
                            OnMotorLongClickListener longClickListener) {
        this.motors = motors;
        this.clickListener = clickListener;
        this.longClickListener = longClickListener;
    }

    @NonNull @Override
    public MotorViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_motor_simple, parent, false);
        return new MotorViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MotorViewHolder holder, int position) {
        ElectricMotor motor = motors.get(position);
        holder.brandText.setText(motor.getBrand());
        holder.powerText.setText(df.format(motor.getPower()) + " кВт");
        holder.rpmText.setText(motor.getRpm() + " об/мин");
        if (motor.getMotorType() != null && !motor.getMotorType().isEmpty()) {
            holder.typeText.setText(motor.getMotorType());
            holder.typeText.setVisibility(View.VISIBLE);
        } else {
            holder.typeText.setVisibility(View.GONE);
        }
        holder.cardView.setSelected(selectedPosition == position);
        holder.itemView.setOnClickListener(v -> { if (clickListener != null) clickListener.onMotorClick(position); });
        holder.itemView.setOnLongClickListener(v -> {
            if (longClickListener != null) { longClickListener.onMotorLongClick(position); return true; }
            return false;
        });
    }

    @Override public int getItemCount() { return motors != null ? motors.size() : 0; }
    public void updateData(List<ElectricMotor> newMotors) { this.motors = newMotors; selectedPosition = -1; notifyDataSetChanged(); }
    public void setSelectedPosition(int p) { selectedPosition = p; notifyDataSetChanged(); }
    public void clearSelection() { selectedPosition = -1; notifyDataSetChanged(); }

    static class MotorViewHolder extends RecyclerView.ViewHolder {
        TextView brandText, powerText, rpmText, typeText;
        CardView cardView;
        MotorViewHolder(@NonNull View v) {
            super(v);
            brandText = v.findViewById(R.id.motorBrand);
            powerText = v.findViewById(R.id.motorPower);
            rpmText   = v.findViewById(R.id.motorRpm);
            typeText  = v.findViewById(R.id.motorType);
            cardView  = v.findViewById(R.id.motorCardView);
        }
    }
}