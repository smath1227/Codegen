package madlang;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;

public class Main {
  public static void main(String[] args) {
    if (args.length < 1 || args.length > 2) {
      System.err.println("Usage: java madlang.Main <file.madl> [output.s]");
      System.exit(1);
    }

    try {
      String filename = args[0];
      String outputFile = args.length == 2 ? args[1] : null;

      MadLangLexer lexer = new MadLangLexer(CharStreams.fromFileName(filename));
      lexer.removeErrorListeners();
      lexer.addErrorListener(ParseErrorListener.INSTANCE);

      CommonTokenStream tokens = new CommonTokenStream(lexer);
      MadLangParser parser = new MadLangParser(tokens);
      parser.removeErrorListeners();
      parser.addErrorListener(ParseErrorListener.INSTANCE);

      MadLangParser.ProgramContext tree = parser.program();

      AstBuilder builder = new AstBuilder();
      List<Stmt> program = builder.build(tree);

      TypeChecker typeChecker = new TypeChecker();
      typeChecker.visitProgram(program);

      if (outputFile != null) {
        try (PrintWriter out = new PrintWriter(new FileWriter(outputFile))) {
          CodeGenerator codeGenerator = new CodeGenerator(out);
          codeGenerator.generate(program);
        }
      }

    } catch (TypeError e) {
      System.err.println(e.getMessage());
      System.exit(1);
    } catch (RuntimeException e) {
      System.err.println(e.getMessage());
      System.exit(1);
    } catch (IOException e) {
      System.err.println("Could not read/write file: " + e.getMessage());
      System.exit(1);
    }
  }
}
