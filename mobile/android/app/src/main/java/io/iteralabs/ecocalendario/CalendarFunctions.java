package io.iteralabs.ecocalendario;

import android.annotation.TargetApi;
import android.app.appfunctions.AppFunctionException;
import android.app.appfunctions.AppFunctionService;
import android.app.appfunctions.ExecuteAppFunctionRequest;
import android.app.appfunctions.ExecuteAppFunctionResponse;
import android.app.appsearch.GenericDocument;
import android.content.pm.SigningInfo;
import android.os.CancellationSignal;
import android.os.OutcomeReceiver;
import java.time.LocalDate;

@TargetApi(36)
public final class CalendarFunctions extends AppFunctionService {
    @Override public void onExecuteFunction(ExecuteAppFunctionRequest request, String caller,
            SigningInfo signingInfo, CancellationSignal cancellationSignal,
            OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException> callback) {
        if (cancellationSignal.isCanceled()) {
            callback.onError(new AppFunctionException(AppFunctionException.ERROR_CANCELLED, "Richiesta annullata"));
            return;
        }
        CalendarQuery query = CalendarQuery.fromId(request.getFunctionIdentifier());
        if (query == null) {
            callback.onError(new AppFunctionException(AppFunctionException.ERROR_FUNCTION_NOT_FOUND, "Funzione sconosciuta"));
            return;
        }
        CalendarQuery.Result result = query.resolve(CalendarData.get(this), LocalDate.now(CalendarData.ROME));
        GenericDocument answer = new GenericDocument.Builder<>("", "", "")
            .setPropertyString(ExecuteAppFunctionResponse.PROPERTY_RETURN_VALUE, result.answer())
            .build();
        callback.onResult(new ExecuteAppFunctionResponse(answer));
    }
}
