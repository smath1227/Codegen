CXX := c++
BUILD_DIR := build
CLASS_DIR := $(BUILD_DIR)/classes
GEN_DIR := gen
ASM_DIR := $(BUILD_DIR)/generated

SPIM_SRC_DIR := spim-src
SPIM_BIN := ./spim
SPIM_STAMP := $(BUILD_DIR)/.spim_ready

ANTLR_VERSION := 4.13.2
ANTLR_JAR := tools/antlr-$(ANTLR_VERSION)-complete.jar
GRAMMAR := grammar/MadLang.g4

FILE ?=
ASM ?=
BASENAME := $(basename $(notdir $(FILE)))
OUT := $(ASM_DIR)/$(BASENAME).s

SRC_FILES = $(shell find src -name '*.java')
GEN_FILES = $(shell find $(GEN_DIR) -name '*.java' 2>/dev/null)

.PHONY: all build generate-parser codegen spim run stats clean check-file check-asm

all: build

check-file:
	@test -n "$(FILE)" || (echo "Usage: make <target> FILE=path/to/program.madl" && exit 1)

check-asm:
	@test -n "$(ASM)" || (echo "Usage: make spim ASM=path/to/program.s" && exit 1)

generate-parser:
	@mkdir -p $(GEN_DIR)
	java -jar $(ANTLR_JAR) -Dlanguage=Java -visitor -no-listener -package madlang -o $(GEN_DIR) $(GRAMMAR)

build: generate-parser
	@mkdir -p $(CLASS_DIR)
	javac -cp "$(ANTLR_JAR)" -d $(CLASS_DIR) $(SRC_FILES) $(GEN_FILES)

$(SPIM_STAMP):
	@mkdir -p $(BUILD_DIR)
	$(MAKE) -C $(SPIM_SRC_DIR) CXX='$(CXX)'
	cp $(SPIM_SRC_DIR)/spim $(SPIM_BIN)
	touch $(SPIM_STAMP)

codegen: check-file build
	@mkdir -p $(ASM_DIR)
	java -cp "$(CLASS_DIR):$(ANTLR_JAR)" madlang.Main $(FILE) $(OUT)

spim: check-asm $(SPIM_STAMP)
	$(SPIM_BIN) -file $(ASM)

run: check-file codegen $(SPIM_STAMP)
	$(SPIM_BIN) -file $(OUT)

stats: check-file codegen $(SPIM_STAMP)
	$(SPIM_BIN) -show_stats -file $(OUT)

clean:
	$(MAKE) -C $(SPIM_SRC_DIR) clean
	rm -rf $(BUILD_DIR) $(GEN_DIR) $(SPIM_BIN)
