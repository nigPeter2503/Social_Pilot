package com.socialpilot.app.data.local.feature;

import android.database.Cursor;
import androidx.sqlite.db.*;

/** Feature adapters operate on the caller's database. No database, migration or authority is opened here. */
public final class FeatureSql {
    public interface Work<T> { T run(); }
    public interface Guard { boolean current(String scope, long connectionRevision); }
    public static final class Conflict extends RuntimeException { public Conflict(){super("CAS conflict");} }
    private FeatureSql() {}
    public static <T> T transaction(SupportSQLiteDatabase db, Work<T> work) {
        db.beginTransaction();
        try { T value=work.run(); db.setTransactionSuccessful(); return value; }
        finally { db.endTransaction(); }
    }
    public static int update(SupportSQLiteDatabase db,String sql,Object... args) {
        try(SupportSQLiteStatement statement=db.compileStatement(sql)) {
            SimpleSQLiteQuery.bind(statement,args); return statement.executeUpdateDelete();
        } catch(java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
    public static long number(SupportSQLiteDatabase db,String sql,Object... args) {
        try(Cursor cursor=db.query(new SimpleSQLiteQuery(sql,args))) { return cursor.moveToFirst()?cursor.getLong(0):0; }
    }
    public static String text(SupportSQLiteDatabase db,String sql,Object... args) {
        try(Cursor cursor=db.query(new SimpleSQLiteQuery(sql,args))) { return cursor.moveToFirst()&&!cursor.isNull(0)?cursor.getString(0):null; }
    }
    public static String required(String text) { if(text==null||text.trim().isEmpty())throw new IllegalArgumentException("Missing storage metadata"); return text; }
}
