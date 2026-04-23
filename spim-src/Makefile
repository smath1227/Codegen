CXX ?= c++
CPU_ABS := $(abspath CPU)
SPIM_SUBDIR := src
SPIM_BIN := spim

.PHONY: all clean

all: $(SPIM_BIN)

$(SPIM_BIN):
	$(MAKE) -C $(SPIM_SUBDIR) CXX='$(CXX)' CPU_DIR=../CPU EXCEPTION_DIR='$(CPU_ABS)' spim
	cp $(SPIM_SUBDIR)/spim $(SPIM_BIN)

clean:
	$(MAKE) -C $(SPIM_SUBDIR) clean
	rm -f $(SPIM_BIN)
