package madlang;

import java.util.List;
import java.util.stream.Collectors;

class TypeChecker implements Expr.Visitor<VarType>, Stmt.Visitor<Void> {

  @FunctionalInterface
  private interface ScopeBody {
    void run() throws TypeError;
  }

  @FunctionalInterface
  private interface ExprBody<R> {
    R run() throws TypeError;
  }

  private static class WrappedTypeError extends RuntimeException {
    private final TypeError error;

    WrappedTypeError(TypeError error) {
      super(error);
      this.error = error;
    }

    TypeError unwrap() {
      return error;
    }
  }

  private final Context context;
  private VarType currentFunctionReturnType;

  TypeChecker() {
    this.context = new Context();
    this.currentFunctionReturnType = null;
  }

  public void visitProgram(List<Stmt> stmts) throws TypeError {
    for (Stmt stmt : stmts) {
      check(stmt);
    }
  }

  private void check(Stmt stmt) throws TypeError {
    try {
      stmt.accept(this);
    } catch (WrappedTypeError e) {
      throw e.unwrap();
    }
  }

  private VarType typeOf(Expr expr) throws TypeError {
    try {
      return expr.accept(this);
    } catch (WrappedTypeError e) {
      throw e.unwrap();
    }
  }

  private void expectType(VarType expected, VarType actual) throws MismatchedTypes {
    if (expected != actual) {
      throw new MismatchedTypes(expected, actual);
    }
  }

  private Context.FunctionSignature signatureOf(Stmt.Function stmt) {
    return new Context.FunctionSignature(
        stmt.params.stream().map(Stmt.Parameter::type).collect(Collectors.toList()),
        stmt.returnType
    );
  }

  private void inNewScope(ScopeBody body) throws TypeError {
    context.enterScope();
    try {
      body.run();
    } finally {
      context.exitScope();
    }
  }

  private VarType currentFunctionReturnType() {
    return currentFunctionReturnType;
  }

  private VarType setCurrentFunctionReturnType(VarType newReturnType) {
    VarType previous = currentFunctionReturnType;
    currentFunctionReturnType = newReturnType;
    return previous;
  }

  private Void wrapVoid(ScopeBody body) {
    try {
      body.run();
      return null;
    } catch (TypeError e) {
      throw new WrappedTypeError(e);
    }
  }

  private <R> R wrapExpr(ExprBody<R> body) {
    try {
      return body.run();
    } catch (TypeError e) {
      throw new WrappedTypeError(e);
    }
  }

  @Override
  public Void visitFunctionStmt(Stmt.Function stmt) {
    return wrapVoid(() -> {
      Context.FunctionSignature sig = signatureOf(stmt);
      context.declareFunction(stmt.name, sig);

      VarType previousReturnType = setCurrentFunctionReturnType(stmt.returnType);

      try {
        inNewScope(() -> {
          for (Stmt.Parameter param : stmt.params) {
            context.declareVar(param.name(), param.type());
          }
          for (Stmt s : stmt.body) {
            check(s);
          }
        });
      } finally {
        setCurrentFunctionReturnType(previousReturnType);
      }
    });
  }

  @Override
  public Void visitIfStmt(Stmt.If stmt) {
    return wrapVoid(() -> {
      VarType condType = typeOf(stmt.condition);
      expectType(VarType.BOOL, condType);

      inNewScope(() -> check(stmt.thenBranch));
      if (stmt.elseBranch != null) {
        inNewScope(() -> check(stmt.elseBranch));
      }
    });
  }

  @Override
  public Void visitReturnStmt(Stmt.Return stmt) {
    return wrapVoid(() -> {
      VarType returnedType = typeOf(stmt.value);
      expectType(currentFunctionReturnType(), returnedType);
    });
  }

  @Override
  public Void visitBlockStmt(Stmt.Block stmt) {
    return wrapVoid(() -> {
      inNewScope(() -> {
        for (Stmt s : stmt.statements) {
          check(s);
        }
      });
    });
  }

  @Override
  public Void visitVarStmt(Stmt.Var stmt) {
    return wrapVoid(() -> {
      if (stmt.initializer != null) {
        VarType initType = typeOf(stmt.initializer);
        expectType(stmt.type, initType);
      }
      context.declareVar(stmt.name, stmt.type);
    });
  }

  @Override
  public Void visitWhileStmt(Stmt.While stmt) {
    return wrapVoid(() -> {
      VarType condType = typeOf(stmt.condition);
      expectType(VarType.BOOL, condType);

      inNewScope(() -> check(stmt.body));
    });
  }

  @Override
  public Void visitExpressionStmt(Stmt.Expression stmt) {
    return wrapVoid(() -> {
      typeOf(stmt.expression);
    });
  }

  @Override
  public Void visitAssignStmt(Stmt.Assign stmt) {
    return wrapVoid(() -> {
      VarType declaredType = context.lookupVariable(stmt.name);
      VarType rhsType = typeOf(stmt.value);
      expectType(declaredType, rhsType);
    });
  }

  @Override
  public VarType visitBinaryExpr(Expr.Binary expr) {
    return wrapExpr(() -> {
      VarType left = typeOf(expr.left);
      VarType right = typeOf(expr.right);

      switch (expr.operator) {
        case PLUS, MINUS, MULTIPLY, DIVIDE, MODULO -> {
          expectType(VarType.INT, left);
          expectType(VarType.INT, right);
          return VarType.INT;
        }
        case LESS, LESS_EQUAL, GREATER, GREATER_EQUAL, EQUAL, NOT_EQUAL -> {
          expectType(VarType.INT, left);
          expectType(VarType.INT, right);
          return VarType.BOOL;
        }
        case AND, OR -> {
          expectType(VarType.BOOL, left);
          expectType(VarType.BOOL, right);
          return VarType.BOOL;
        }
        default -> throw new UnsupportedOperationException("Unknown binary operator: " + expr.operator);
      }
    });
  }

  @Override
  public VarType visitLiteralExpr(Expr.Literal expr) {
    return wrapExpr(() -> {
      if (expr.value instanceof Integer || expr.value instanceof Long) {
        return VarType.INT;
      } else if (expr.value instanceof Boolean) {
        return VarType.BOOL;
      }
      throw new UnsupportedOperationException("Unknown literal type: " + expr.value.getClass());
    });
  }

  @Override
  public VarType visitUnaryExpr(Expr.Unary expr) {
    return wrapExpr(() -> {
      VarType operandType = typeOf(expr.right);

      switch (expr.operator) {
        case MINUS -> {
          expectType(VarType.INT, operandType);
          return VarType.INT;
        }
        case NOT -> {
          expectType(VarType.BOOL, operandType);
          return VarType.BOOL;
        }
        default -> throw new UnsupportedOperationException("Unknown unary operator: " + expr.operator);
      }
    });
  }

  @Override
  public VarType visitVariableExpr(Expr.Variable expr) {
    return wrapExpr(() -> context.lookupVariable(expr.name));
  }

  @Override
  public VarType visitCallExpr(Expr.Call expr) {
    return wrapExpr(() -> {
      Context.FunctionSignature sig = context.lookupFunction(expr.name);

      if (expr.arguments.size() != sig.arity()) {
        throw new WrongArgumentCount(expr.name, sig.arity(), expr.arguments.size());
      }

      List<VarType> paramTypes = sig.parameterTypes();
      for (int i = 0; i < expr.arguments.size(); i++) {
        VarType argType = typeOf(expr.arguments.get(i));
        expectType(paramTypes.get(i), argType);
      }

      return sig.returnType();
    });
  }
}
