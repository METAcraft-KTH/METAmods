package se.metacraft.lib.util.error_reporters;

import net.minecraft.util.ProblemReporter;
import org.apache.logging.log4j.Logger;

public class LoggingErrorReporter extends ProblemReporter.Collector implements AutoCloseable {

	private final Logger logger;

	public LoggingErrorReporter(Logger logger) {
		this.logger = logger;
	}

	public LoggingErrorReporter(ProblemReporter.PathElement context, Logger logger) {
		super(context);
		this.logger = logger;
	}

	public static LoggingErrorReporter create(ProblemReporter.PathElement context, Logger logger) {
		return new LoggingErrorReporter(context, logger);
	}

	@Override
	public void close() {
		if (!this.hasAnyProblems()) {
			this.logger.warn("[{}] Serialization errors:\n{}", this.logger.getName(), this.getTreeReport());
		}
	}
}
