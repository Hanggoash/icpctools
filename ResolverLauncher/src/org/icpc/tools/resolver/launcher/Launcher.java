package org.icpc.tools.resolver.launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the resolver command line from the settings and finds the resolver installation.
 */
public class Launcher {
	public static final String RESOLVER_MAIN = "org.icpc.tools.resolver.Resolver";

	/** Generated files go to &lt;csv folder&gt;/resolver-output unless another folder is set. */
	public static File defaultOutputDir(Settings s) {
		if (s.outputDir != null && !s.outputDir.isBlank())
			return new File(s.outputDir.trim());
		String input = s.inputMode == Settings.InputMode.FEED ? s.feedFile : s.submissionsCsv;
		File f = new File(input.trim()).getAbsoluteFile();
		return new File(f.getParentFile(), "resolver-output");
	}

	static boolean isResolverDir(File dir) {
		return dir != null && new File(new File(dir, "lib"), "resolver.jar").isFile();
	}

	/**
	 * The resolver folder: the configured one, or the folder this launcher was unpacked into
	 * (launcher jar in lib/ next to resolver.jar).
	 */
	public static File findResolverDir(Settings s) {
		if (s.resolverDir != null && !s.resolverDir.isBlank()) {
			File f = new File(s.resolverDir.trim());
			if (isResolverDir(f))
				return f;
		}
		try {
			File jar = new File(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			File root = jar.getParentFile() == null ? null : jar.getParentFile().getParentFile();
			if (isResolverDir(root))
				return root;
		} catch (Exception e) {
			// ignore
		}
		return null;
	}

	public static String javaExecutable() {
		File bin = new File(System.getProperty("java.home"), "bin");
		if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
			// javaw: no extra console window behind the resolver (output still reaches the log)
			File f = new File(bin, "javaw.exe");
			if (f.isFile())
				return f.getAbsolutePath();
			f = new File(bin, "java.exe");
			return f.isFile() ? f.getAbsolutePath() : "java";
		}
		File f = new File(bin, "java");
		return f.isFile() ? f.getAbsolutePath() : "java";
	}

	/** The resolver's own options (everything after the contest source). */
	public static List<String> resolverOptions(Settings s) {
		List<String> a = new ArrayList<>();
		if (s.singleStep > 0) {
			a.add("--singleStep");
			a.add(s.singleStep + "");
		}
		if (Math.abs(s.speed - 1.0) > 1e-9) {
			a.add("--speed");
			a.add(trim(s.speed));
		}
		if (s.advanceLine > 0) {
			a.add("--advanceLine");
			a.add(s.advanceLine + "");
		}
		if (s.awardLines)
			a.add("--awardLines");
		if (s.display > 1) {
			a.add("--display");
			a.add(s.display + "");
		}
		if (s.rowDisplayOffset != 4) {
			a.add("--rowDisplayOffset");
			a.add(s.rowDisplayOffset + "");
		}
		if (s.displayName != null && !s.displayName.isBlank()) {
			a.add("--display_name");
			a.add(s.displayName);
		}
		if (s.pause > 0) {
			a.add("--pause");
			a.add(s.pause + "");
		}
		if (s.light)
			a.add("--light");
		if (s.test)
			a.add("--test");
		if (s.info)
			a.add("--info");
		return a;
	}

	public static List<String> command(Settings s, File resolverDir, File source) {
		List<String> c = new ArrayList<>();
		c.add(javaExecutable());
		c.add("-Xmx4096m");
		c.add("-cp");
		c.add(new File(resolverDir, "lib").getAbsolutePath() + File.separator + "*");
		c.add(RESOLVER_MAIN);
		c.add(source.getAbsolutePath());
		c.addAll(resolverOptions(s));
		return c;
	}

	/** A copy-pasteable version of the command, for the preview box and the log. */
	public static String describe(Settings s, List<String> command) {
		StringBuilder sb = new StringBuilder();
		if (s.font != null && !s.font.isBlank())
			sb.append("ICPC_FONT=").append(shellQuote(s.font)).append(' ');
		for (String part : command)
			sb.append(shellQuote(part)).append(' ');
		return sb.toString().trim();
	}

	public static Process start(Settings s, File resolverDir, File source) throws Exception {
		ProcessBuilder pb = new ProcessBuilder(command(s, resolverDir, source));
		pb.directory(resolverDir);
		pb.redirectErrorStream(true);
		if (s.font != null && !s.font.isBlank())
			pb.environment().put("ICPC_FONT", s.font.trim());
		return pb.start();
	}

	private static String trim(double d) {
		String s = Double.toString(d);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	private static String shellQuote(String s) {
		if (s.matches("[A-Za-z0-9_./:=*-]+"))
			return s;
		return "\"" + s.replace("\"", "\\\"") + "\"";
	}
}
