package com.copyrightsuk.copyright.shared.database;

import com.arjuna.ats.internal.jta.transaction.arjunacore.jca.SubordinationManager;
import com.arjuna.ats.jta.TransactionManager;
import com.google.protobuf.Struct;
import com.google.protobuf.Value;
import io.grpc.*;
import io.grpc.protobuf.ProtoUtils;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.ServerCalls;
import java.io.File;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.transaction.xa.*;

/** XA control channel. An endpoint is dedicated to one trusted coordinator. */
public final class TransactionRpc {
  private static final String SERVICE = "copyright.internal.v1.Transaction";
  private static final Base64.Encoder ENC = Base64.getEncoder();
  private static final Base64.Decoder DEC = Base64.getDecoder();

  private TransactionRpc() {}

  public static ManagedChannel connect(String host, int port, File trust, File cert, File key)
      throws Exception {
    return Grpc.newChannelBuilderForAddress(
            host,
            port,
            TlsChannelCredentials.newBuilder().trustManager(trust).keyManager(cert, key).build())
        .build();
  }

  private static MethodDescriptor<Struct, Struct> method(String op) {
    var codec = ProtoUtils.marshaller(Struct.getDefaultInstance());
    return MethodDescriptor.<Struct, Struct>newBuilder()
        .setType(MethodDescriptor.MethodType.UNARY)
        .setFullMethodName(SERVICE + "/" + op)
        .setRequestMarshaller(codec)
        .setResponseMarshaller(codec)
        .build();
  }

  public static Server server(int port, File trust, File cert, File key, Command handler)
      throws Exception {
    var service = ServerServiceDefinition.builder(SERVICE);
    for (String op : List.of("Execute", "Prepare", "Commit", "Rollback", "Recover")) {
      service.addMethod(
          method(op),
          ServerCalls.asyncUnaryCall(
              (request, result) -> {
                try {
                  result.onNext(invoke(op, request, handler));
                  result.onCompleted();
                } catch (XAException e) {
                  result.onNext(number("error", e.errorCode));
                  result.onCompleted();
                } catch (Exception e) {
                  result.onError(Status.ABORTED.asRuntimeException());
                }
              }));
    }
    var credentials =
        TlsServerCredentials.newBuilder()
            .keyManager(cert, key)
            .trustManager(trust)
            .clientAuth(TlsServerCredentials.ClientAuth.REQUIRE)
            .build();
    return Grpc.newServerBuilderForPort(port, credentials).addService(service.build()).build();
  }

  @FunctionalInterface
  public interface Command {
    byte[] execute(byte[] payload) throws Exception;
  }

  private record Branch(int format, byte[] global, byte[] branch) implements Xid {
    public int getFormatId() {
      return format;
    }

    public byte[] getGlobalTransactionId() {
      return global.clone();
    }

    public byte[] getBranchQualifier() {
      return branch.clone();
    }
  }

  private static Value binary(byte[] data) {
    return Value.newBuilder().setStringValue(ENC.encodeToString(data)).build();
  }

  private static byte[] bytes(Struct s, String key) {
    return DEC.decode(s.getFieldsOrThrow(key).getStringValue());
  }

  private static Struct number(String name, int value) {
    return Struct.newBuilder()
        .putFields(name, Value.newBuilder().setNumberValue(value).build())
        .build();
  }

  private static Struct xid(Xid x) {
    return number("format", x.getFormatId()).toBuilder()
        .putFields("global", binary(x.getGlobalTransactionId()))
        .putFields("branch", binary(x.getBranchQualifier()))
        .build();
  }

  private static Xid xid(Struct s) {
    return new Branch(
        (int) s.getFieldsOrThrow("format").getNumberValue(),
        bytes(s, "global"),
        bytes(s, "branch"));
  }

  private static Struct invoke(String op, Struct s, Command handler) throws Exception {
    var terminator = SubordinationManager.getXATerminator();
    if ("Recover".equals(op)) {
      var response = Struct.newBuilder();
      var ids = terminator.recover((int) s.getFieldsOrThrow("flag").getNumberValue());
      if (ids != null)
        for (var id : ids)
          response.putFields(
              Integer.toString(response.getFieldsCount()),
              Value.newBuilder().setStructValue(xid(id)).build());
      return response.build();
    }
    var id = xid(s);
    switch (op) {
      case "Execute" -> {
        var tx = SubordinationManager.getTransactionImporter().importTransaction(id, 60);
        var tm = TransactionManager.transactionManager();
        tm.resume(tx);
        try {
          return Struct.newBuilder()
              .putFields("payload", binary(handler.execute(bytes(s, "payload"))))
              .build();
        } catch (Exception e) {
          tx.setRollbackOnly();
          throw e;
        } finally {
          tm.suspend();
        }
      }
      case "Prepare", "Commit" -> {
        boolean prepare = "Prepare".equals(op);
        boolean one = !prepare && s.getFieldsOrThrow("one").getBoolValue();
        // Hibernate flushes in beforeCompletion. The RPC executor thread may differ from Execute.
        var tm = TransactionManager.transactionManager();
        boolean associated = false;
        try {
          if (prepare || one) {
            var imported = SubordinationManager.getTransactionImporter().getImportedTransaction(id);
            if (imported == null) throw new XAException(XAException.XAER_NOTA);
            tm.resume(imported);
            associated = true;
          }
          if (prepare) return number("vote", terminator.prepare(id));
          terminator.commit(id, one);
        } finally {
          if (associated) tm.suspend();
        }
      }
      case "Rollback" -> terminator.rollback(id);
      default -> throw new IllegalArgumentException();
    }
    return Struct.getDefaultInstance();
  }

  public static final class Participant implements XAResource {
    private final Channel channel;
    private final int deadline;
    private Xid active;

    public Participant(Channel channel) {
      this(channel, 45);
    }

    Participant(Channel channel, int deadline) {
      this.channel = channel;
      this.deadline = deadline;
    }

    private Struct call(String operation, Struct request) throws XAException {
      try {
        var response =
            ClientCalls.blockingUnaryCall(
                channel,
                method(operation),
                CallOptions.DEFAULT.withDeadlineAfter(deadline, TimeUnit.SECONDS),
                request);
        if (response.containsFields("error"))
          throw new XAException((int) response.getFieldsOrThrow("error").getNumberValue());
        return response;
      } catch (StatusRuntimeException unavailable) {
        var failure = new XAException(XAException.XAER_RMFAIL);
        failure.initCause(unavailable);
        throw failure;
      }
    }

    public byte[] execute(byte[] request) throws XAException {
      if (active == null) throw new XAException(XAException.XAER_PROTO);
      return bytes(
          call("Execute", xid(active).toBuilder().putFields("payload", binary(request)).build()),
          "payload");
    }

    public void start(Xid id, int flags) throws XAException {
      if (active != null || flags != TMNOFLAGS) throw new XAException(XAException.XAER_PROTO);
      active = id;
    }

    public void end(Xid id, int flags) throws XAException {
      if (active == null || !xid(active).equals(xid(id)) || flags == TMSUSPEND)
        throw new XAException(XAException.XAER_PROTO);
      active = null;
    }

    public int prepare(Xid id) throws XAException {
      return (int) call("Prepare", xid(id)).getFieldsOrThrow("vote").getNumberValue();
    }

    public void commit(Xid id, boolean one) throws XAException {
      call(
          "Commit",
          xid(id).toBuilder()
              .putFields("one", Value.newBuilder().setBoolValue(one).build())
              .build());
    }

    public void rollback(Xid id) throws XAException {
      call("Rollback", xid(id));
    }

    public Xid[] recover(int flag) throws XAException {
      return call("Recover", number("flag", flag)).getFieldsMap().values().stream()
          .map(v -> xid(v.getStructValue()))
          .toArray(Xid[]::new);
    }

    public boolean isSameRM(XAResource other) {
      return this == other;
    }

    public void forget(Xid id) throws XAException {
      throw new XAException(XAException.XAER_PROTO);
    }

    public int getTransactionTimeout() {
      return 60;
    }

    public boolean setTransactionTimeout(int timeout) {
      return timeout == 60;
    }
  }
}
