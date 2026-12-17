package androidx.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Заглушка androidx-аннотации RequiresApi в стиле Nullable/NonNull этого проекта. */
@Retention(RetentionPolicy.CLASS)
public @interface RequiresApi {
    int value();
}
