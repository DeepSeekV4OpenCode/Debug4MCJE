package dev.debug4j.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a config field as user-editable. The options screen builds itself from
 * these annotations, so adding a new setting only requires adding a field here
 * and a translation entry.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Option {
	/** Suffix of the translation key, e.g. {@code general.enabled}. */
	String key();

	Tab tab();

	/** Inclusive lower bound for numeric options. */
	double min() default 0;

	/** Inclusive upper bound for numeric options. */
	double max() default 0;

	/** Renders an integer as an ARGB colour swatch. */
	boolean color() default false;

	/** Renders an integer as a keyboard key code. */
	boolean keybind() default false;

	/** Renders an integer or string as a free-form text field. */
	boolean text() default false;
}
