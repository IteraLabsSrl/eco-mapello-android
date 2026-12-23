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
        String explicit = CalendarQuery.requestedTown(request.getParameters().getPropertyString("comune"));
        String town = explicit.isEmpty() ? Towns.selected(this) : explicit;
        LocalDate now = LocalDate.now(CalendarData.ROME);
        String response = switch (town) {
            case "mapello" -> {
                CalendarData data = explicit.isEmpty() ? CalendarData.get(this) : CalendarData.bundled(this);
                yield (data.imported() ? "" : "Mapello. ") + query.resolve(data, now).answer();
            }
            case "acireale", "ron1", "ron2", "mascali" -> query.localAnswer(AciSchedule.load(this,town),now);
            case "ron" -> "Per Roncadelle specifica zona 1 o zona 2.";
            default -> "Comune non disponibile. Scegli Mapello, Acireale, Mascali o Roncadelle con la zona.";
        };
        GenericDocument answer = new GenericDocument.Builder<>("", "", "")
            .setPropertyString(ExecuteAppFunctionResponse.PROPERTY_RETURN_VALUE, response)
            .build();
        callback.onResult(new ExecuteAppFunctionResponse(answer));
    }
}
