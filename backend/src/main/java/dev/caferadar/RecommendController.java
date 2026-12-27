package dev.caferadar;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@RestController
public class RecommendController {
    record Request(
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lon,
            @NotNull @Min(200) @Max(3000) Integer radius,
            @NotNull Recommender.Need need,
            @NotNull Recommender.Seating seating,
            @NotNull Recommender.Craving craving,
            @NotNull Recommender.Smoking smoking,
            boolean wheelchair,
            boolean vegetarian,
            boolean vegan,
            boolean wifi,
            boolean toilets,
            boolean airConditioning,
            boolean dogs) {}

    private final CafeSource source;

    RecommendController(CafeSource source) {
        this.source = source;
    }

    @PostMapping("/api/recommendations")
    List<Recommender.Recommendation> recommend(@Valid @RequestBody Request r) {
        var answers = new Recommender.Answers(r.need(), r.seating(), r.craving(), r.smoking(), r.wheelchair(),
                r.vegetarian(), r.vegan(), r.wifi(), r.toilets(), r.airConditioning(), r.dogs());
        return Recommender.rank(source.near(r.lat(), r.lon(), r.radius()), answers, r.lat(), r.lon(), r.radius());
    }

    @ExceptionHandler(RestClientException.class)
    ProblemDetail overpassDown() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The cafe map service is unavailable right now. Try again in a minute.");
    }
}
