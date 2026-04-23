package madlang;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class Context {
  enum BindingKind {
    VARIABLE,
    FUNCTION
  }

  static record FunctionSignature(List<VarType> parameterTypes, VarType returnType) {
    FunctionSignature {
      parameterTypes = List.copyOf(parameterTypes);
    }

    int arity() {
      return parameterTypes.size();
    }
  }

  static final class Binding {
    private final BindingKind kind;
    private final VarType variableType;
    private final FunctionSignature functionSignature;

    private Binding(BindingKind kind, VarType variableType, FunctionSignature functionSignature) {
      this.kind = kind;
      this.variableType = variableType;
      this.functionSignature = functionSignature;
    }

    static Binding variable(VarType type) {
      return new Binding(BindingKind.VARIABLE, type, null);
    }

    static Binding function(FunctionSignature signature) {
      return new Binding(BindingKind.FUNCTION, null, signature);
    }

    BindingKind kind() {
      return kind;
    }

    boolean isVariable() {
      return kind == BindingKind.VARIABLE;
    }

    boolean isFunction() {
      return kind == BindingKind.FUNCTION;
    }

    VarType variableType() {
      if (!isVariable()) {
        throw new IllegalStateException();
      }
      return variableType;
    }

    FunctionSignature functionSignature() {
      if (!isFunction()) {
        throw new IllegalStateException();
      }
      return functionSignature;
    }
  }

  private final Deque<Map<String, Binding>> scopes;

  Context() {
    scopes = new ArrayDeque<>();
    enterScope();
    installBuiltins();
  }

  void enterScope() {
    scopes.push(new HashMap<>());
  }

  void exitScope() {
    if (scopes.size() == 1) {
      throw new IllegalStateException();
    }
    scopes.pop();
  }

  boolean isDeclaredInCurrentScope(String name) {
    return currentScope().containsKey(name);
  }

  void declareVar(String name, VarType type) throws DuplicateDeclaration {
    declare(name, Binding.variable(type));
  }

  void declareFunction(String name, FunctionSignature signature) throws DuplicateDeclaration {
    declare(name, Binding.function(signature));
  }

  boolean isBound(String name) {
    return findBinding(name) != null;
  }

  boolean isBoundAsVariable(String name) {
    Binding binding = findBinding(name);
    return binding != null && binding.isVariable();
  }

  boolean isBoundAsFunction(String name) {
    Binding binding = findBinding(name);
    return binding != null && binding.isFunction();
  }

  Binding resolve(String name) throws UnboundReference {
    Binding binding = findBinding(name);
    if (binding == null) {
      throw new UnboundReference(name);
    }
    return binding;
  }

  VarType lookupVariable(String name) throws UnboundReference {
    Binding binding = resolve(name);
    if (!binding.isVariable()) {
      throw new UnboundReference(name);
    }
    return binding.variableType();
  }

  FunctionSignature lookupFunction(String name) throws TypeError {
    Binding binding = resolve(name);
    if (!binding.isFunction()) {
      throw new IllegalApplication(name);
    }
    return binding.functionSignature();
  }

  private void declare(String name, Binding binding) throws DuplicateDeclaration {
    Map<String, Binding> scope = currentScope();
    if (scope.containsKey(name)) {
      throw new DuplicateDeclaration(name);
    }
    scope.put(name, binding);
  }

  private Map<String, Binding> currentScope() {
    return scopes.peek();
  }

  private Binding findBinding(String name) {
    for (Map<String, Binding> scope : scopes) {
      Binding binding = scope.get(name);
      if (binding != null) {
        return binding;
      }
    }
    return null;
  }

  private void installBuiltins() {
    Map<String, Binding> global = currentScope();
    global.put("input", Binding.function(new FunctionSignature(List.of(), VarType.INT)));
    global.put("output", Binding.function(new FunctionSignature(List.of(VarType.INT), VarType.INT)));
  }
}
