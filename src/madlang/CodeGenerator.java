package madlang;

import java.io.PrintWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CodeGenerator {

  private static final class CapturedVarInfo {
    final boolean isParameter;
    final int value; // param index if isParameter, otherwise local offset in parent frame

    CapturedVarInfo(boolean isParameter, int value) {
      this.isParameter = isParameter;
      this.value = value;
    }

    static CapturedVarInfo parameter(int index) {
      return new CapturedVarInfo(true, index);
    }

    static CapturedVarInfo local(int offset) {
      return new CapturedVarInfo(false, offset);
    }
  }

  private static final class FunctionInfo {
    final Stmt.Function function;
    final FunctionInfo parent;
    final String emittedLabel;
    final Map<String, FunctionInfo> visibleOuterFunctions;
    final Map<String, CapturedVarInfo> visibleOuterVariables;
    int localCount;

    FunctionInfo(
        Stmt.Function function,
        FunctionInfo parent,
        String emittedLabel,
        Map<String, FunctionInfo> visibleOuterFunctions,
        Map<String, CapturedVarInfo> visibleOuterVariables
    ) {
      this.function = function;
      this.parent = parent;
      this.emittedLabel = emittedLabel;
      this.visibleOuterFunctions = visibleOuterFunctions;
      this.visibleOuterVariables = visibleOuterVariables;
      this.localCount = 0;
    }
  }

  private final PrintWriter out;
  private final Set<String> globals = new HashSet<>();

  private final List<FunctionInfo> allFunctions = new ArrayList<>();
  private final IdentityHashMap<Stmt.Function, FunctionInfo> functionInfos = new IdentityHashMap<>();
  private final IdentityHashMap<Stmt.Var, Integer> declarationOffsets = new IdentityHashMap<>();

  private Stmt.Function currentFunction = null;
  private FunctionInfo currentFunctionInfo = null;
  private String currentExitLabel = null;
  private int labelCounter = 0;

  private final Deque<Map<String, Integer>> localScopes = new ArrayDeque<>();
  private final Deque<Map<String, FunctionInfo>> visibleFunctionScopes = new ArrayDeque<>();
  private int localCount = 0;

  public CodeGenerator(PrintWriter out) {
    this.out = out;
  }

  public void generate(List<Stmt> program) {
    emitGlobals(program);
    analyzeFunctions(program);
    emitTextHeader();
    emitFunctions();
    emitRuntime();
  }

  private void emitGlobals(List<Stmt> program) {
    boolean emittedData = false;

    for (Stmt stmt : program) {
      if (stmt instanceof Stmt.Var var) {
        if (!emittedData) {
          out.println(".data");
          emittedData = true;
        }

        globals.add(var.name);
        out.print(globalLabel(var.name) + ": .word ");
        out.println(globalInitialValue(var));
      }
    }

    if (emittedData) {
      out.println();
    }
  }

  private int globalInitialValue(Stmt.Var var) {
    if (var.initializer == null) {
      return 0;
    }

    if (var.initializer instanceof Expr.Literal lit) {
      if (lit.value instanceof Boolean b) {
        return b ? 1 : 0;
      }
      if (lit.value instanceof Integer i) {
        return i;
      }
      if (lit.value instanceof Long l) {
        return l.intValue();
      }
    }

    throw new UnsupportedOperationException(
        "Global initializer for '" + var.name + "' must be a literal in this wave.");
  }

  private void analyzeFunctions(List<Stmt> program) {
    allFunctions.clear();
    functionInfos.clear();
    declarationOffsets.clear();

    Deque<Map<String, FunctionInfo>> functionScopes = new ArrayDeque<>();
    Deque<Map<String, CapturedVarInfo>> variableScopes = new ArrayDeque<>();

    functionScopes.push(new java.util.HashMap<>());
    variableScopes.push(new java.util.HashMap<>());

    for (Stmt stmt : program) {
      analyzeFunctionDecls(stmt, null, functionScopes, variableScopes, null);
    }

    functionScopes.pop();
    variableScopes.pop();
  }

  private void analyzeFunctionDecls(
      Stmt stmt,
      FunctionInfo currentOwner,
      Deque<Map<String, FunctionInfo>> functionScopes,
      Deque<Map<String, CapturedVarInfo>> variableScopes,
      int[] nextLocalOffset
  ) {
    if (stmt instanceof Stmt.Block block) {
      functionScopes.push(new java.util.HashMap<>());
      variableScopes.push(new java.util.HashMap<>());
      for (Stmt s : block.statements) {
        analyzeFunctionDecls(s, currentOwner, functionScopes, variableScopes, nextLocalOffset);
      }
      variableScopes.pop();
      functionScopes.pop();
      return;
    }

    if (stmt instanceof Stmt.If ifStmt) {
      functionScopes.push(new java.util.HashMap<>());
      variableScopes.push(new java.util.HashMap<>());
      analyzeFunctionDecls(ifStmt.thenBranch, currentOwner, functionScopes, variableScopes, nextLocalOffset);
      variableScopes.pop();
      functionScopes.pop();

      if (ifStmt.elseBranch != null) {
        functionScopes.push(new java.util.HashMap<>());
        variableScopes.push(new java.util.HashMap<>());
        analyzeFunctionDecls(ifStmt.elseBranch, currentOwner, functionScopes, variableScopes, nextLocalOffset);
        variableScopes.pop();
        functionScopes.pop();
      }
      return;
    }

    if (stmt instanceof Stmt.While whileStmt) {
      functionScopes.push(new java.util.HashMap<>());
      variableScopes.push(new java.util.HashMap<>());
      analyzeFunctionDecls(whileStmt.body, currentOwner, functionScopes, variableScopes, nextLocalOffset);
      variableScopes.pop();
      functionScopes.pop();
      return;
    }

    if (stmt instanceof Stmt.Var var) {
      if (currentOwner != null) {
        int offset = nextLocalOffset[0];
        declarationOffsets.put(var, offset);
        nextLocalOffset[0] += 4;
        variableScopes.peek().put(var.name, CapturedVarInfo.local(offset));
      }
      return;
    }

    if (stmt instanceof Stmt.Function fn) {
      String label = mangledFunctionLabel(fn.name, currentOwner);
      FunctionInfo info = new FunctionInfo(
          fn,
          currentOwner,
          label,
          flattenVisibleFunctions(functionScopes),
          flattenVisibleVariables(variableScopes)
      );

      functionInfos.put(fn, info);
      allFunctions.add(info);

      // visible from this point onward in the current block
      functionScopes.peek().put(fn.name, info);

      // analyze nested declarations inside this function body
      functionScopes.push(new java.util.HashMap<>());
      variableScopes.push(new java.util.HashMap<>());

      // self visible for recursion inside its own body
      functionScopes.peek().put(fn.name, info);

      // params are visible throughout the body and can be captured
      for (int i = 0; i < fn.params.size(); i++) {
        Stmt.Parameter param = fn.params.get(i);
        variableScopes.peek().put(param.name(), CapturedVarInfo.parameter(i));
      }

      int[] childNextLocalOffset = new int[]{8};
      for (Stmt s : fn.body) {
        analyzeFunctionDecls(s, info, functionScopes, variableScopes, childNextLocalOffset);
      }
      info.localCount = (childNextLocalOffset[0] - 8) / 4;

      variableScopes.pop();
      functionScopes.pop();
    }
  }

  private Map<String, FunctionInfo> flattenVisibleFunctions(
      Deque<Map<String, FunctionInfo>> scopes
  ) {
    Map<String, FunctionInfo> result = new java.util.HashMap<>();
    for (Map<String, FunctionInfo> scope : scopes) {
      for (Map.Entry<String, FunctionInfo> entry : scope.entrySet()) {
        result.putIfAbsent(entry.getKey(), entry.getValue());
      }
    }
    return result;
  }

  private Map<String, CapturedVarInfo> flattenVisibleVariables(
      Deque<Map<String, CapturedVarInfo>> scopes
  ) {
    Map<String, CapturedVarInfo> result = new java.util.HashMap<>();
    for (Map<String, CapturedVarInfo> scope : scopes) {
      for (Map.Entry<String, CapturedVarInfo> entry : scope.entrySet()) {
        result.putIfAbsent(entry.getKey(), entry.getValue());
      }
    }
    return result;
  }

  private void emitTextHeader() {
    out.println(".text");
    out.println(".globl main");
    out.println();
  }

  private void emitFunctions() {
    for (FunctionInfo info : allFunctions) {
      emitFunction(info);
      out.println();
    }
  }

  private void emitFunction(FunctionInfo info) {
    Stmt.Function fn = info.function;

    currentFunction = fn;
    currentFunctionInfo = info;
    currentExitLabel = freshLabel(info.emittedLabel + "_exit");
    localCount = info.localCount;

    int frameSize = 8 + 4 * localCount;

    emitLabel(info.emittedLabel);
    emit("subu $sp, $sp, " + frameSize);
    emit("sw $fp, 0($sp)");
    emit("sw $ra, 4($sp)");
    emit("move $fp, $sp");
    emit("subu $sp, $sp, 4"); // scratch/eval stack starts below the frame

    enterScope();
    declareVisibleFunction(info);

    for (Stmt stmt : fn.body) {
      emitStmt(stmt);
    }

    exitScope();

    emit("li $v0, 0");
    emit("j " + currentExitLabel);

    emitLabel(currentExitLabel);
    if (fn.name.equals("main")) {
      emit("li $v0, 10");
      emit("syscall");
    } else {
      emit("move $sp, $fp");
      emit("lw $fp, 0($sp)");
      emit("lw $ra, 4($sp)");
      emit("addu $sp, $sp, " + frameSize);
      emit("jr $ra");
    }

    currentFunction = null;
    currentFunctionInfo = null;
    currentExitLabel = null;
    localScopes.clear();
    visibleFunctionScopes.clear();
    localCount = 0;
  }

  private void emitStmt(Stmt stmt) {
    if (stmt instanceof Stmt.Return ret) {
      emitExpr(ret.value);
      emit("j " + currentExitLabel);
      return;
    }

    if (stmt instanceof Stmt.Expression exprStmt) {
      emitExpr(exprStmt.expression);
      return;
    }

    if (stmt instanceof Stmt.Block block) {
      enterScope();
      for (Stmt s : block.statements) {
        emitStmt(s);
      }
      exitScope();
      return;
    }

    if (stmt instanceof Stmt.Var var) {
      // declaration becomes visible after initializer
      if (var.initializer != null) {
        emitExpr(var.initializer);
      } else {
        emit("li $v0, 0");
      }

      Integer offset = declarationOffsets.get(var);
      if (offset == null) {
        throw new UnsupportedOperationException(
            "No stack slot assigned to local declaration '" + var.name + "'");
      }

      emit("sw $v0, " + offset + "($fp)");
      declareLocal(var.name, offset);
      return;
    }

    if (stmt instanceof Stmt.Assign assign) {
      emitExpr(assign.value);
      emitStore(assign.name);
      return;
    }

    if (stmt instanceof Stmt.If ifStmt) {
      String elseLabel = freshLabel("if_else");
      String endLabel = freshLabel("if_end");

      emitExpr(ifStmt.condition);
      emit("beq $v0, $zero, " + elseLabel);

      enterScope();
      emitStmt(ifStmt.thenBranch);
      exitScope();
      emit("j " + endLabel);

      emitLabel(elseLabel);
      if (ifStmt.elseBranch != null) {
        enterScope();
        emitStmt(ifStmt.elseBranch);
        exitScope();
      }

      emitLabel(endLabel);
      return;
    }

    if (stmt instanceof Stmt.While whileStmt) {
      String startLabel = freshLabel("while_start");
      String endLabel = freshLabel("while_end");

      emitLabel(startLabel);
      emitExpr(whileStmt.condition);
      emit("beq $v0, $zero, " + endLabel);

      enterScope();
      emitStmt(whileStmt.body);
      exitScope();

      emit("j " + startLabel);
      emitLabel(endLabel);
      return;
    }

    if (stmt instanceof Stmt.Function fn) {
      declareVisibleFunction(functionInfos.get(fn));
      return;
    }

    throw new UnsupportedOperationException(
        "Statement kind not supported yet in this wave: " + stmt.getClass().getSimpleName());
  }

  private void emitExpr(Expr expr) {
    if (expr instanceof Expr.Literal lit) {
      emitLiteral(lit);
      return;
    }

    if (expr instanceof Expr.Variable var) {
      emitVariable(var);
      return;
    }

    if (expr instanceof Expr.Unary unary) {
      emitUnary(unary);
      return;
    }

    if (expr instanceof Expr.Binary binary) {
      emitBinary(binary);
      return;
    }

    if (expr instanceof Expr.Call call) {
      emitCall(call);
      return;
    }

    throw new UnsupportedOperationException(
        "Expression kind not supported yet: " + expr.getClass().getSimpleName());
  }

  private void emitLiteral(Expr.Literal lit) {
    if (lit.value instanceof Boolean b) {
      emit("li $v0, " + (b ? 1 : 0));
      return;
    }
    if (lit.value instanceof Integer i) {
      emit("li $v0, " + i);
      return;
    }
    if (lit.value instanceof Long l) {
      emit("li $v0, " + l.intValue());
      return;
    }

    throw new UnsupportedOperationException("Unknown literal type: " + lit.value);
  }

  private void emitVariable(Expr.Variable var) {
    Integer localOffset = lookupLocal(var.name);
    if (localOffset != null) {
      emit("lw $v0, " + localOffset + "($fp)");
      return;
    }

    if (currentFunction != null) {
      int index = paramIndex(var.name, currentFunction.params);
      if (index != -1) {
        int offset = paramOffset(index, currentFunction.params.size(), localCount);
        emit("lw $v0, " + offset + "($fp)");
        return;
      }
    }

    CapturedVarInfo captured = lookupCapturedVariable(var.name);
    if (captured != null) {
      emitLoadCapturedVariable(captured);
      return;
    }

    if (globals.contains(var.name)) {
      emit("lw $v0, " + globalLabel(var.name));
      return;
    }

    throw new UnsupportedOperationException("Unknown variable '" + var.name + "'");
  }

  private void emitStore(String name) {
    Integer localOffset = lookupLocal(name);
    if (localOffset != null) {
      emit("sw $v0, " + localOffset + "($fp)");
      return;
    }

    CapturedVarInfo captured = lookupCapturedVariable(name);
    if (captured != null) {
      emitStoreCapturedVariable(captured);
      return;
    }

    if (globals.contains(name)) {
      emit("sw $v0, " + globalLabel(name));
      return;
    }

    throw new UnsupportedOperationException(
        "Assignment only supports locals/globals/captured parent vars in this wave: '" + name + "'");
  }

  private void emitLoadCapturedVariable(CapturedVarInfo captured) {
    emit("lw $t1, " + staticLinkOffset(currentFunction.params.size(), localCount) + "($fp)");
    if (captured.isParameter) {
      int parentOffset = paramOffset(
          captured.value,
          currentFunctionInfo.parent.function.params.size(),
          currentFunctionInfo.parent.localCount
      );
      emit("lw $v0, " + parentOffset + "($t1)");
    } else {
      emit("lw $v0, " + captured.value + "($t1)");
    }
  }

  private void emitStoreCapturedVariable(CapturedVarInfo captured) {
    emit("lw $t1, " + staticLinkOffset(currentFunction.params.size(), localCount) + "($fp)");
    if (captured.isParameter) {
      int parentOffset = paramOffset(
          captured.value,
          currentFunctionInfo.parent.function.params.size(),
          currentFunctionInfo.parent.localCount
      );
      emit("sw $v0, " + parentOffset + "($t1)");
    } else {
      emit("sw $v0, " + captured.value + "($t1)");
    }
  }

  private void emitUnary(Expr.Unary unary) {
    emitExpr(unary.right);

    switch (unary.operator) {
      case MINUS -> emit("subu $v0, $zero, $v0");
      case NOT -> emit("seq $v0, $v0, $zero");
      default -> throw new UnsupportedOperationException(
          "Unary operator not supported: " + unary.operator);
    }
  }

  private void emitBinary(Expr.Binary binary) {
    if (binary.operator == Operator.AND) {
      emitShortCircuitAnd(binary);
      return;
    }

    if (binary.operator == Operator.OR) {
      emitShortCircuitOr(binary);
      return;
    }

    emitExpr(binary.left);
    push("$v0");
    emitExpr(binary.right);
    pop("$t0");

    switch (binary.operator) {
      case PLUS -> emit("addu $v0, $t0, $v0");
      case MINUS -> emit("subu $v0, $t0, $v0");
      case MULTIPLY -> {
        emit("mult $t0, $v0");
        emit("mflo $v0");
      }
      case DIVIDE -> {
        emit("div $t0, $v0");
        emit("mflo $v0");
      }
      case MODULO -> {
        emit("div $t0, $v0");
        emit("mfhi $v0");
      }
      case LESS -> emit("slt $v0, $t0, $v0");
      case GREATER -> emit("slt $v0, $v0, $t0");
      case LESS_EQUAL -> {
        emit("slt $t1, $v0, $t0");
        emit("xori $v0, $t1, 1");
      }
      case GREATER_EQUAL -> {
        emit("slt $t1, $t0, $v0");
        emit("xori $v0, $t1, 1");
      }
      case EQUAL -> emit("seq $v0, $t0, $v0");
      case NOT_EQUAL -> emit("sne $v0, $t0, $v0");
      default -> throw new UnsupportedOperationException(
          "Binary operator not supported: " + binary.operator);
    }
  }

  private void emitShortCircuitAnd(Expr.Binary binary) {
    String falseLabel = freshLabel("and_false");
    String endLabel = freshLabel("and_end");

    emitExpr(binary.left);
    emit("beq $v0, $zero, " + falseLabel);

    emitExpr(binary.right);
    emit("beq $v0, $zero, " + falseLabel);

    emit("li $v0, 1");
    emit("j " + endLabel);

    emitLabel(falseLabel);
    emit("li $v0, 0");

    emitLabel(endLabel);
  }

  private void emitShortCircuitOr(Expr.Binary binary) {
    String trueLabel = freshLabel("or_true");
    String endLabel = freshLabel("or_end");

    emitExpr(binary.left);
    emit("bne $v0, $zero, " + trueLabel);

    emitExpr(binary.right);
    emit("bne $v0, $zero, " + trueLabel);

    emit("li $v0, 0");
    emit("j " + endLabel);

    emitLabel(trueLabel);
    emit("li $v0, 1");

    emitLabel(endLabel);
  }

  private void emitCall(Expr.Call call) {
    FunctionInfo target = lookupVisibleFunction(call.name);
    int pushedWords = 0;

    if (target != null && target.parent != null) {
      emitStaticLinkArgument(target);
      pushedWords++;
    }

    for (Expr arg : call.arguments) {
      emitExpr(arg);
      push("$v0");
      pushedWords++;
    }

    if (target != null) {
      emit("jal " + target.emittedLabel);
    } else {
      emit("jal " + functionLabel(call.name));
    }

    if (pushedWords != 0) {
      emit("addu $sp, $sp, " + (4 * pushedWords));
    }
  }

  private void emitStaticLinkArgument(FunctionInfo target) {
    // direct child call from parent: pass current frame
    if (target.parent == currentFunctionInfo) {
      emit("move $v0, $fp");
      push("$v0");
      return;
    }

    // recursive/sibling nested call: reuse our current static link (points to shared parent frame)
    if (currentFunctionInfo != null
        && currentFunctionInfo.parent != null
        && target.parent == currentFunctionInfo.parent) {
      emit("lw $v0, " + staticLinkOffset(currentFunction.params.size(), localCount) + "($fp)");
      push("$v0");
      return;
    }

    throw new UnsupportedOperationException(
        "Only one-level static-link calls are supported in this wave: " + target.function.name);
  }

  private int paramIndex(String name, List<Stmt.Parameter> params) {
    for (int i = 0; i < params.size(); i++) {
      if (params.get(i).name().equals(name)) {
        return i;
      }
    }
    return -1;
  }

  private int paramOffset(int paramIndex, int paramCount, int localCount) {
    int frameSize = 8 + 4 * localCount;
    return frameSize + 4 * (paramCount - paramIndex);
  }

  private int staticLinkOffset(int paramCount, int localCount) {
    int frameSize = 8 + 4 * localCount;
    return frameSize + 4 * (paramCount + 1);
  }

  private void enterScope() {
    localScopes.push(new java.util.HashMap<>());
    visibleFunctionScopes.push(new java.util.HashMap<>());
  }

  private void exitScope() {
    localScopes.pop();
    visibleFunctionScopes.pop();
  }

  private void declareLocal(String name, int offset) {
    localScopes.peek().put(name, offset);
  }

  private Integer lookupLocal(String name) {
    for (Map<String, Integer> scope : localScopes) {
      Integer offset = scope.get(name);
      if (offset != null) {
        return offset;
      }
    }
    return null;
  }

  private void declareVisibleFunction(FunctionInfo info) {
    visibleFunctionScopes.peek().put(info.function.name, info);
  }

  private FunctionInfo lookupVisibleFunction(String name) {
    for (Map<String, FunctionInfo> scope : visibleFunctionScopes) {
      FunctionInfo info = scope.get(name);
      if (info != null) {
        return info;
      }
    }

    if (currentFunctionInfo != null) {
      FunctionInfo outer = currentFunctionInfo.visibleOuterFunctions.get(name);
      if (outer != null) {
        return outer;
      }
    }

    return null;
  }

  private CapturedVarInfo lookupCapturedVariable(String name) {
    if (currentFunctionInfo == null || currentFunctionInfo.parent == null) {
      return null;
    }
    return currentFunctionInfo.visibleOuterVariables.get(name);
  }

  private String mangledFunctionLabel(String name, FunctionInfo parent) {
    if (parent == null) {
      return name.equals("main") ? "main" : "_" + name;
    }

    String parentBase = parent.emittedLabel.startsWith("_")
        ? parent.emittedLabel.substring(1)
        : parent.emittedLabel;

    return "_" + parentBase + "__" + name;
  }

  private String functionLabel(String name) {
    if (name.equals("main")) {
      return "main";
    }
    if (name.equals("input") || name.equals("output")) {
      return name;
    }
    return "_" + name;
  }

  private String globalLabel(String name) {
    return "_" + name;
  }

  private String freshLabel(String base) {
    return base + "_" + (labelCounter++);
  }

  private void emitLabel(String label) {
    out.println(label + ":");
  }

  private void emit(String instruction) {
    out.println("    " + instruction);
  }

  private void push(String reg) {
    emit("sw " + reg + ", 0($sp)");
    emit("subu $sp, $sp, 4");
  }

  private void pop(String reg) {
    emit("lw " + reg + ", 4($sp)");
    emit("addu $sp, $sp, 4");
  }

  private void emitRuntime() {
    out.println("input:");
    emit("subu $sp, $sp, 8");
    emit("sw $fp, 0($sp)");
    emit("sw $ra, 4($sp)");
    emit("move $fp, $sp");
    emit("li $v0, 5");
    emit("syscall");
    emit("move $sp, $fp");
    emit("lw $fp, 0($sp)");
    emit("lw $ra, 4($sp)");
    emit("addu $sp, $sp, 8");
    emit("jr $ra");
    out.println();

    out.println("output:");
    emit("subu $sp, $sp, 12");
    emit("sw $fp, 0($sp)");
    emit("sw $ra, 4($sp)");
    emit("sw $a0, 8($sp)");
    emit("move $fp, $sp");
    emit("lw $a0, 16($fp)");
    emit("li $v0, 1");
    emit("syscall");
    emit("li $a0, 10");
    emit("li $v0, 11");
    emit("syscall");
    emit("li $v0, 0");
    emit("lw $a0, 8($fp)");
    emit("move $sp, $fp");
    emit("lw $fp, 0($sp)");
    emit("lw $ra, 4($sp)");
    emit("addu $sp, $sp, 12");
    emit("jr $ra");
  }
}
