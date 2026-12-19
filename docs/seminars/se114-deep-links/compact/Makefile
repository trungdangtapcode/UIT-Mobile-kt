TECTONIC ?= tectonic
PYGMENTIZE ?= uv run --no-project --with pygments pygmentize
CODE_STYLE ?= xcode
CODE_OUTPUT = -f latex -O style=$(CODE_STYLE)
CODE_FRAME = frame=leftline,rulecolor=\color{UITAccent},framesep=2mm,xleftmargin=2.5mm

.PHONY: pdf highlight
pdf:
	mkdir -p build
	$(TECTONIC) --keep-logs --outdir build main.tex
	cp build/main.pdf build/SE114-Deep-Links-15min.pdf

highlight:
	$(PYGMENTIZE) -S $(CODE_STYLE) -f latex > snippets/code-style.tex
	$(PYGMENTIZE) -l kotlin $(CODE_OUTPUT) -P 'verboptions=fontsize=\KotlinSize,$(CODE_FRAME)' snippets/WidgetPending.kt > snippets/WidgetPending.tex
	$(PYGMENTIZE) -l kotlin $(CODE_OUTPUT) -P 'verboptions=fontsize=\KotlinSize,$(CODE_FRAME)' snippets/WidgetDate.kt > snippets/WidgetDate.tex
	$(PYGMENTIZE) -l xml $(CODE_OUTPUT) -P 'verboptions=fontsize=\CodeSize,$(CODE_FRAME)' snippets/AppLinksManifest.xml > snippets/AppLinksManifest.tex
	$(PYGMENTIZE) -l json $(CODE_OUTPUT) -P 'verboptions=fontsize=\CodeSize,$(CODE_FRAME)' snippets/AppLinksStatement.json > snippets/AppLinksStatement.tex
	$(PYGMENTIZE) -l bash $(CODE_OUTPUT) -P 'verboptions=fontsize=\CodeSize,$(CODE_FRAME)' snippets/AppLinksCheck.sh > snippets/AppLinksCheck.tex
