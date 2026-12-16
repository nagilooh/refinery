package tools.refinery.measurement;

public enum Abstraction {
	ABSTRACT_1("abstract1"),
	ABSTRACT_5("abstract5"),
	ABSTRACT_20("abstract20"),
	CONCRETE("concrete");

	private final String fileInfix;

	Abstraction(String fileInfix) {
		this.fileInfix = fileInfix;
	}

	public String getFileInfix() {
		return fileInfix;
	}

	public boolean isConcrete() {
		return this == CONCRETE;
	}
}
