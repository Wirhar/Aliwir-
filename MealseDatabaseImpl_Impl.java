package com.example.aliwir;

/**
 * Заглушка для Room: Room.databaseBuilder ищет реализацию по имени
 * "<КлассБазы>_Impl" через рефлексию. В CodeAssist нет annotation
 * processing, поэтому вся реализация написана вручную в MealseDatabaseImpl,
 * а этот наследник нужен только для успешного поиска при build().
 * (Перенос из Mealse: com.my.mealse.messenger.data.MealseDatabaseImpl_Impl.)
 */
public class MealseDatabaseImpl_Impl extends MealseDatabaseImpl {
    // Все методы реализованы в родителе MealseDatabaseImpl.
}