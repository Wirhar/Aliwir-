package com.example.aliwir;

import androidx.room.RoomDatabase;
import com.example.aliwir.ConversationDao;
import com.example.aliwir.MessageDao;
import com.example.aliwir.OutboxDao;
import com.example.aliwir.ParticipantDao;

// УБРАЛИ @Database, чтобы Room не искал _Impl
public abstract class MealseDatabase extends RoomDatabase {
    public static final String DB_NAME = "mealse_messenger.db";
    public abstract ConversationDao conversationDao();
    public abstract ParticipantDao participantDao();
    public abstract MessageDao messageDao();
    public abstract OutboxDao outboxDao();
}