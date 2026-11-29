package dev.debug4j.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** Reflection bridge between {@link Config} and the options screen. */
public final class ConfigSchema {
	public record Def(Field field, Option option, Object owner, Object defaultValue) {
		public String labelKey() {
			return "debug4j.option." + option.key();
		}

		public String tooltipKey() {
			return labelKey() + ".tooltip";
		}

		public String humanName() {
			String name = field.getName();
			StringBuilder out = new StringBuilder(name.length() + 4);
			for (int i = 0; i < name.length(); i++) {
				char c = name.charAt(i);
				if (i > 0 && Character.isUpperCase(c)) out.append(' ');
				out.append(i == 0 ? Character.toUpperCase(c) : c);
			}
			return out.toString();
		}
	}

	private ConfigSchema() {
	}

	public static List<Def> build(Tab tab, Config current) {
		List<Def> out = new ArrayList<>();
		collect(current, new Config(), tab, out);
		return out;
	}

	private static void collect(Object current, Object defaults, Tab tab, List<Def> out) {
		for (Field field : current.getClass().getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers())) continue;
			field.setAccessible(true);
			Option option = field.getAnnotation(Option.class);
			try {
				if (option != null) {
					if (option.tab() == tab) {
						out.add(new Def(field, option, current, field.get(defaults)));
					}
				} else if (field.getType().getEnclosingClass() == Config.class) {
					Object child = field.get(current);
					Object childDefault = field.get(defaults);
					if (child != null && childDefault != null) {
						collect(child, childDefault, tab, out);
					}
				}
			} catch (IllegalAccessException e) {
				throw new IllegalStateException("Cannot read config field " + field, e);
			}
		}
	}
}
